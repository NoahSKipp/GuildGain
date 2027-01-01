import { PrismaClient } from '@prisma/client';
import type { FastifyInstance } from 'fastify';
import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import { buildApp } from '../src/app.js';
import { loadEnv } from '../src/config/env.js';
import { invalidateServerSettingsCache } from '../src/services/server-settings-service.js';

// These tests delete all data: point DATABASE_URL at a throwaway database.
const DATABASE_URL =
  process.env.DATABASE_URL ?? 'postgresql://guildgain:guildgain@127.0.0.1:5432/guildgain?schema=public';
const REDIS_URL = process.env.REDIS_URL ?? 'redis://127.0.0.1:6379';

interface Member { token: string; id: string }
let prisma: PrismaClient;
let app: FastifyInstance;

async function register(username: string): Promise<Member> {
  const res = await app.inject({
    method: 'POST', url: '/api/v1/auth/local/register',
    payload: { username, displayName: username, password: 'test-password-1' },
  });
  expect(res.statusCode, res.body).toBe(201);
  return { token: res.json().accessToken, id: res.json().user.id };
}
const call = (who: Member, method: 'GET' | 'POST' | 'PATCH', url: string, payload?: object, zone?: string) =>
  app.inject({
    method, url: `/api/v1${url}`, payload,
    headers: { authorization: `Bearer ${who.token}`, ...(zone ? { 'x-timezone': zone } : {}) },
  });
const storedZone = async (who: Member) => (await prisma.user.findUniqueOrThrow({ where: { id: who.id } })).timezone;
const storedLog = (who: Member, externalRecordId: string) =>
  prisma.activityLog.findUniqueOrThrow({ where: { userId_externalRecordId: { userId: who.id, externalRecordId } } });
const sync = (who: Member, record: object, zone?: string) =>
  call(who, 'POST', '/activities/sync', { records: [record] }, zone);

beforeAll(async () => {
  prisma = new PrismaClient({ datasources: { db: { url: DATABASE_URL } } });
  const env = loadEnv({
    NODE_ENV: 'test', DATABASE_URL, REDIS_URL, PUBLIC_BASE_URL: 'https://guildgain.test', LOG_LEVEL: 'silent',
  });
  await prisma.competition.deleteMany();
  await prisma.guild.deleteMany();
  await prisma.user.deleteMany();
  await prisma.serverSettings.deleteMany();
  invalidateServerSettingsCache();
  app = await buildApp({ env, prisma, enableScheduler: false, enableRateLimit: false });
  const setup = await app.inject({
    method: 'POST', url: '/api/v1/setup/bootstrap',
    payload: { adminUsername: 'owner', adminDisplayName: 'Owner', adminPassword: 'test-password-1' },
  });
  expect(setup.statusCode, setup.body).toBeLessThan(300);
});

afterAll(async () => {
  await app.close();
  await prisma.$disconnect();
});

describe("a player's zone and log dates", () => {
  it('stores a real zone and ignores a bad one', async () => {
    const who = await register('zoe');
    expect((await call(who, 'GET', '/activities/me', undefined, 'Europe/Berlin')).statusCode).toBe(200);
    expect(await storedZone(who)).toBe('Europe/Berlin');
    for (const bad of ['Nowhere/Town', '+05:30']) {
      expect((await call(who, 'GET', '/activities/me', undefined, bad)).statusCode).toBe(200);
      expect(await storedZone(who)).toBe('Europe/Berlin');
    }
  });

  it('dates a manual log on the day it was made there', async () => {
    const who = await register('max');
    const res = await call(who, 'POST', '/activities/manual',
      { metricType: 'REPS', value: 5, recordedAt: '2027-01-04T23:30:00Z' }, 'Europe/Berlin');
    expect(res.statusCode, res.body).toBe(201);
    expect((await storedLog(who, res.json().externalRecordId)).localDate).toBe('2027-01-05');
  });

  it("takes the phone's date for health data unless it is far off", async () => {
    const who = await register('lea');
    const record = (id: string, localDate: string) => ({
      externalRecordId: id, metricType: 'STEPS', value: 100, recordedAt: '2027-01-04T23:30:00Z', metadata: { localDate },
    });
    await sync(who, record('hc:a', '2027-01-04'), 'Europe/Berlin');
    await sync(who, record('hc:b', '2027-03-01'), 'Europe/Berlin');
    expect((await storedLog(who, 'hc:a')).localDate).toBe('2027-01-04');
    expect((await storedLog(who, 'hc:b')).localDate).toBe('2027-01-05');
  });

  it("keeps a day total's first date when it grows after a flight", async () => {
    const who = await register('kim');
    const record = (value: number) => ({
      externalRecordId: 'hc:day:STEPS:1', metricType: 'STEPS', value, recordedAt: '2027-01-04T20:00:00Z',
    });
    await sync(who, record(100), 'Europe/Berlin');
    await sync(who, record(200), 'Pacific/Kiritimati');
    const log = await storedLog(who, 'hc:day:STEPS:1');
    expect([log.value, log.localDate]).toEqual([200, '2027-01-04']);
  });
});
