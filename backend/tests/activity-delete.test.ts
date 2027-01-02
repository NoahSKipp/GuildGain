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
const call = (who: Member, method: 'GET' | 'POST' | 'DELETE', url: string, payload?: object) =>
  app.inject({ method, url: `/api/v1${url}`, payload, headers: { authorization: `Bearer ${who.token}` } });

const challenge = async (who: Member) => {
  const res = await call(who, 'POST', '/competitions', {
    name: 'Pushups', sportCategory: 'STRENGTH', metricType: 'REPS',
    winCondition: 'MOST_IN_TIMEFRAME', durationHours: 48, rulesConfig: null,
  });
  expect(res.statusCode, res.body).toBe(201);
  return res.json().id as string;
};
const log = async (who: Member, competitionId: string, value: number) => {
  const res = await call(who, 'POST', '/activities/manual', { competitionId, metricType: 'REPS', value });
  expect(res.statusCode, res.body).toBe(201);
  return res.json().id as string;
};
const total = async (who: Member, competitionId: string) =>
  (await prisma.competitionParticipant.findFirstOrThrow({ where: { competitionId, userId: who.id } })).currentValue;
const exists = async (id: string) => (await prisma.activityLog.count({ where: { id } })) === 1;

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

describe('removing a logged session', () => {
  it('takes it off the challenge total', async () => {
    const who = await register('ann');
    const id = await challenge(who);
    await log(who, id, 30);
    const mistake = await log(who, id, 300);
    expect(await total(who, id)).toBe(330);

    expect((await call(who, 'DELETE', `/activities/${mistake}`)).statusCode).toBe(204);

    expect(await exists(mistake)).toBe(false);
    expect(await total(who, id)).toBe(30);
  });

  it("leaves someone else's session alone", async () => {
    const owner = await register('ben');
    const other = await register('cat');
    const logged = await log(owner, await challenge(owner), 20);

    expect((await call(other, 'DELETE', `/activities/${logged}`)).statusCode).toBe(404);
    expect(await exists(logged)).toBe(true);
  });

  it('keeps synced health data', async () => {
    const who = await register('dee');
    const synced = await call(who, 'POST', '/activities/sync', {
      records: [{ externalRecordId: 'hc:1', metricType: 'STEPS', value: 900, recordedAt: new Date().toISOString() }],
    });
    expect(synced.statusCode, synced.body).toBe(200);
    const row = await prisma.activityLog.findFirstOrThrow({ where: { userId: who.id } });

    expect((await call(who, 'DELETE', `/activities/${row.id}`)).statusCode).toBe(403);
    expect(await exists(row.id)).toBe(true);
  });

  it('keeps a session that a finished challenge counted', async () => {
    const who = await register('eli');
    const id = await challenge(who);
    const logged = await log(who, id, 10);
    await prisma.competition.update({ where: { id }, data: { status: 'COMPLETED' } });

    expect((await call(who, 'DELETE', `/activities/${logged}`)).statusCode).toBe(409);
    expect(await exists(logged)).toBe(true);
  });
});
