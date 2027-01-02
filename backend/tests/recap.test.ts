import fs from 'node:fs/promises';
import os from 'node:os';
import path from 'node:path';
import { randomUUID } from 'node:crypto';
import { PrismaClient } from '@prisma/client';
import type { FastifyInstance } from 'fastify';
import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { seedPresets } from '../prisma/seed.js';
import { buildApp } from '../src/app.js';
import { loadEnv } from '../src/config/env.js';
import { invalidateServerSettingsCache } from '../src/services/server-settings-service.js';

// These tests delete all data: point DATABASE_URL at a throwaway database.
const DATABASE_URL =
  process.env.DATABASE_URL ?? 'postgresql://guildgain:guildgain@127.0.0.1:5432/guildgain?schema=public';
const REDIS_URL = process.env.REDIS_URL ?? 'redis://127.0.0.1:6379';
const HOUR = 3_600_000;
const DAY = 24 * HOUR;

/** Yesterday, for a viewer on UTC. */
const dayEnd = Date.parse(`${new Date().toISOString().slice(0, 10)}T00:00:00.000Z`);
const dayStart = dayEnd - DAY;

/** The local day `daysBack` days before yesterday. */
function day(daysBack = 0) {
  const start = dayStart - daysBack * DAY;
  return {
    localDate: new Date(start).toISOString().slice(0, 10),
    dayStart: new Date(start).toISOString(),
    dayEnd: new Date(start + DAY).toISOString(),
  };
}

interface Member {
  token: string;
  id: string;
}

let prisma: PrismaClient;
let app: FastifyInstance;
let uploadDir: string;
let owner: Member;
let mate: Member;
let outsider: Member;
let guildId: string;
let logReads = 0;

function call(who: Member, method: 'GET' | 'POST' | 'DELETE', url: string, payload?: object) {
  return app.inject({ method, url, payload, headers: { authorization: `Bearer ${who.token}` } });
}

async function register(username: string): Promise<Member> {
  const res = await app.inject({
    method: 'POST',
    url: '/api/v1/auth/local/register',
    payload: { username, displayName: username, password: 'test-password-1' },
  });
  expect(res.statusCode).toBe(201);
  return { token: res.json().accessToken, id: res.json().user.id };
}

/** A challenge that has been running for five days, joined by everyone from the start. */
async function challenge(extra: Record<string, unknown> = {}): Promise<string> {
  const res = await call(owner, 'POST', '/api/v1/competitions', {
    name: 'Morning miles',
    sportCategory: 'RUNNING',
    metricType: 'DISTANCE_KM',
    winCondition: 'MOST_IN_TIMEFRAME',
    guildId,
    startTime: new Date(dayStart - 5 * DAY).toISOString(),
    endTime: new Date(dayEnd + 5 * DAY).toISOString(),
    invitedUserIds: [mate.id],
    ...extra,
  });
  expect(res.statusCode, res.body).toBeLessThan(300);
  const id = res.json().id;
  await prisma.competitionParticipant.updateMany({
    where: { competitionId: id },
    data: { joinedAt: new Date(dayStart - 5 * DAY) },
  });
  return id;
}

const quota = (baseTarget: number, extra: Record<string, unknown> = {}) => ({
  winCondition: 'DAILY_QUOTA_STREAK',
  rulesConfig: { cadence: 'DAILY', progression: { type: 'FIXED', baseTarget }, ...extra },
});

/** A session `hour` hours into the day `daysBack` days before yesterday. */
async function log(
  who: Member,
  competitionId: string,
  value: number,
  { hour = 8, daysBack = 0, externalRecordId = `manual:${randomUUID()}` } = {},
) {
  await prisma.activityLog.create({
    data: {
      userId: who.id,
      competitionId,
      source: 'MANUAL',
      externalRecordId,
      metricType: 'DISTANCE_KM',
      value,
      recordedAt: new Date(dayStart - daysBack * DAY + hour * HOUR),
    },
  });
}

function getRecap(who: Member, window: object = day()) {
  const query = new URLSearchParams(window as Record<string, string>).toString();
  return call(who, 'GET', `/api/v1/guilds/${guildId}/recap?${query}`);
}

async function recap(who: Member = owner, window: object = day()) {
  const res = await getRecap(who, window);
  expect(res.statusCode, res.body).toBe(200);
  return res.json();
}

/** The member's row in the recap's first challenge. */
const row = (body: any, who: Member) =>
  body.challenges[0]?.members.find((m: any) => m.user.id === who.id);

beforeAll(async () => {
  uploadDir = await fs.mkdtemp(path.join(os.tmpdir(), 'guildgain-recap-'));
  prisma = new PrismaClient({ datasources: { db: { url: DATABASE_URL } }, log: [{ emit: 'event', level: 'query' }] });
  (prisma as PrismaClient<never, 'query'>).$on('query', (event) => {
    if (event.query.startsWith('SELECT') && event.query.includes('"activity_logs"')) logReads++;
  });

  await prisma.guildEvent.deleteMany();
  await prisma.xpLedger.deleteMany();
  await prisma.activityLog.deleteMany();
  await prisma.competitionParticipant.deleteMany();
  await prisma.competition.deleteMany();
  await prisma.competitionTemplate.deleteMany({ where: { isSystemPreset: false } });
  await prisma.friendship.deleteMany();
  await prisma.guildMember.deleteMany();
  await prisma.guild.deleteMany();
  await prisma.user.deleteMany();
  await prisma.serverSettings.deleteMany();
  invalidateServerSettingsCache();
  await seedPresets(prisma);

  const env = loadEnv({
    NODE_ENV: 'test',
    DATABASE_URL,
    REDIS_URL,
    PUBLIC_BASE_URL: 'https://guildgain.test',
    UPLOAD_DIR: uploadDir,
    LOG_LEVEL: 'silent',
  });
  app = await buildApp({ env, prisma, enableScheduler: false, enableRateLimit: false });

  const setup = await app.inject({
    method: 'POST',
    url: '/api/v1/setup/bootstrap',
    payload: { adminUsername: 'owner', adminDisplayName: 'Owner', adminPassword: 'test-password-1' },
  });
  expect(setup.statusCode, setup.body).toBeLessThan(300);
  const login = await app.inject({
    method: 'POST',
    url: '/api/v1/auth/local/login',
    payload: { username: 'owner', password: 'test-password-1' },
  });
  owner = { token: login.json().accessToken, id: login.json().user.id };
  mate = await register('mate');
  outsider = await register('outsider');

  const guild = await call(owner, 'POST', '/api/v1/guilds', { name: 'Recap crew' });
  expect(guild.statusCode, guild.body).toBeLessThan(300);
  guildId = guild.json().id;
  const joined = await call(mate, 'POST', '/api/v1/guilds/join', { inviteCode: guild.json().inviteCode });
  expect(joined.statusCode, joined.body).toBeLessThan(300);
});

beforeEach(async () => {
  await prisma.activityLog.deleteMany();
  await prisma.competition.deleteMany();
  await prisma.notification.deleteMany();
  await prisma.guildRoast.deleteMany();
});

afterAll(async () => {
  if (app) await app.close();
  if (prisma) await prisma.$disconnect();
  if (uploadDir) await fs.rm(uploadDir, { recursive: true, force: true });
});

describe('yesterday in a guild', () => {
  it('lists who did it', async () => {
    const id = await challenge(quota(50));
    await log(owner, id, 20, { hour: 7 });
    await log(owner, id, 30, { hour: 12 });

    const body = await recap();
    expect(body.guild).toEqual({ id: guildId, name: 'Recap crew' });
    expect(body.hidden).toBe(false);
    expect(body.score).toEqual({ done: 1, total: 2, pending: 0 });
    expect(body.challenges[0].goal).toEqual({ value: 50, period: 'DAY' });
    expect(body.challenges[0].members.map((m: any) => m.user.id)).toEqual([owner.id, mate.id]);
    expect(row(body, owner)).toMatchObject({ status: 'DONE', total: 50, roasts: [] });
    expect(row(body, owner).sessions).toEqual([
      { value: 20, recordedAt: new Date(dayStart + 7 * HOUR).toISOString() },
      { value: 30, recordedAt: new Date(dayStart + 12 * HOUR).toISOString() },
    ]);
    expect(row(body, mate)).toMatchObject({ status: 'NONE', total: 0, sessions: [] });
  });

  it('short of a daily goal', async () => {
    const id = await challenge(quota(50));
    await log(mate, id, 10);
    expect(row(await recap(), mate).status).toBe('SHORT');
  });

  it('without a daily goal anything counts', async () => {
    const id = await challenge({
      rulesConfig: { cadence: 'WEEKLY', progression: { type: 'FIXED', baseTarget: 20 } },
    });
    await log(mate, id, 1);
    expect(row(await recap(), mate).status).toBe('DONE');
  });

  it('late joiners are not listed', async () => {
    const id = await challenge();
    await prisma.competitionParticipant.update({
      where: { competitionId_userId: { competitionId: id, userId: mate.id } },
      data: { joinedAt: new Date(dayStart + 20 * HOUR) },
    });
    const body = await recap();
    expect(row(body, mate)).toBeUndefined();
    expect(body.score.total).toBe(1);
  });

  it('a challenge started late in the day is left out', async () => {
    await challenge({ startTime: new Date(dayStart + 20 * HOUR).toISOString() });
    expect((await recap()).challenges).toEqual([]);
  });

  it('knocked out before the day are not listed', async () => {
    const id = await challenge({
      ...quota(1),
      winCondition: 'LAST_STANDING',
      startTime: new Date(dayStart - 2 * DAY).toISOString(),
    });
    await log(owner, id, 1, { daysBack: 2 });
    await log(owner, id, 1, { daysBack: 1 });
    await log(mate, id, 1, { daysBack: 2 });
    expect(row(await recap(), mate)).toBeUndefined();

    await log(mate, id, 1, { daysBack: 1 });
    expect(row(await recap(), mate).status).toBe('NONE');
  });

  it('a rest day is left out', async () => {
    const weekday = new Date(dayStart).getUTCDay() || 7;
    await challenge(quota(1, { activeDaysOfWeek: [(weekday % 7) + 1] }));
    expect((await recap()).challenges).toEqual([]);
  });

  it('a points challenge is shown in points', async () => {
    const id = await challenge({
      winCondition: 'MULTI_METRIC_POINTS',
      rulesConfig: { metricWeights: [{ metricType: 'DISTANCE_KM', pointsPerUnit: 10 }] },
    });
    await log(mate, id, 2);
    const body = await recap();
    expect(body.challenges[0]).toMatchObject({ metricType: 'CUSTOM_POINTS', unitLabel: null });
    expect(row(body, mate).total).toBe(20);
  });

  const race = { winCondition: 'FIRST_TO_GOAL', targetValue: 100 };

  it('a race already won is over', async () => {
    const id = await challenge(race);
    await prisma.competition.update({
      where: { id },
      data: { status: 'COMPLETED', settledAt: new Date(dayStart - DAY) },
    });
    expect((await recap()).challenges).toEqual([]);
  });

  it('someone who already reached the target is not listed', async () => {
    const id = await challenge(race);
    await prisma.competitionParticipant.update({
      where: { competitionId_userId: { competitionId: id, userId: mate.id } },
      data: { goalCompletedAt: new Date(dayStart - DAY) },
    });
    const body = await recap();
    expect(row(body, mate)).toBeUndefined();
    expect(row(body, owner).status).toBe('NONE');
  });

  it('a challenge that ended early in the day is left out', async () => {
    // Only a challenge on a shared clock can end in the middle of a day.
    const id = await challenge();
    await prisma.competition.update({
      where: { id }, data: { startDate: null, endDate: null, endTime: new Date(dayStart + 2 * HOUR) },
    });
    expect((await recap()).challenges).toEqual([]);
    await prisma.competition.update({ where: { id }, data: { endTime: new Date(dayStart + 20 * HOUR) } });
    expect((await recap()).challenges).toHaveLength(1);
  });

  it('weekend points count towards the daily goal', async () => {
    const weekend = [0, 1, 2, 3, 4, 5].find((k) =>
      [0, 6].includes(new Date(dayStart - k * DAY).getUTCDay()),
    )!;
    const id = await challenge(quota(50, { weekendMultiplier: 2 }));
    await log(mate, id, 25, { daysBack: weekend });
    expect(row(await recap(owner, day(weekend)), mate).status).toBe('DONE');
  });

  it('daily totals have no time', async () => {
    const id = await challenge(quota(5));
    await log(mate, id, 5, { hour: 0, externalRecordId: 'hc:day:distance:1' });
    const member = row(await recap(), mate);
    expect(member).toMatchObject({ status: 'DONE', total: 5, tags: [] });
    expect(member.sessions).toEqual([{ value: 5, recordedAt: null }]);
  });

  it('tags', async () => {
    const id = await challenge(quota(5));
    await log(owner, id, 2, { hour: 6 });
    await log(owner, id, 3, { hour: 9 });
    await log(mate, id, 5, { hour: 22 });
    const body = await recap();
    expect(row(body, owner).tags).toEqual(['FIRST_IN']);
    expect(row(body, mate).tags).toEqual(['CUTTING_IT_CLOSE', 'ONE_GO']);
  });

  it('members only, for a day that has ended', async () => {
    expect((await getRecap(outsider)).statusCode).toBe(403);
    const notOver = { ...day(-1) };
    expect((await getRecap(owner, notOver)).statusCode).toBe(400);
    expect((await getRecap(owner, { ...day(), dayEnd: day().dayStart })).statusCode).toBe(400);
  });

  it('a hidden guild board hides the recap', async () => {
    await challenge();
    await prisma.user.update({ where: { id: mate.id }, data: { preferences: { showGuildBoard: false } } });
    const body = await recap(mate);
    await prisma.user.update({ where: { id: mate.id }, data: { preferences: {} } });
    expect(body).toMatchObject({ hidden: true, challenges: [], score: { done: 0, total: 0 } });
  });
});

describe('the full-guild streak', () => {
  const both = async (id: string, daysBack: number) => {
    await log(owner, id, 1, { daysBack });
    await log(mate, id, 1, { daysBack });
  };

  it('counts full days', async () => {
    const id = await challenge(quota(1));
    for (const daysBack of [0, 1, 2]) await both(id, daysBack);
    expect((await recap()).streak).toEqual({ days: 3, broken: false });
  });

  it('a miss breaks it', async () => {
    const id = await challenge(quota(1));
    for (const daysBack of [1, 2]) await both(id, daysBack);
    await log(owner, id, 1);
    expect((await recap()).streak).toEqual({ days: 2, broken: true });
  });

  it('days with nobody listed are skipped', async () => {
    const weekday = (daysBack: number) => new Date(dayStart - daysBack * DAY).getUTCDay() || 7;
    const id = await challenge(
      quota(1, { activeDaysOfWeek: [1, 2, 3, 4, 5, 6, 7].filter((d) => d !== weekday(1)) }),
    );
    for (const daysBack of [0, 2]) await both(id, daysBack);
    expect((await recap()).streak).toEqual({ days: 2, broken: false });
  });

  it('costs one log read', async () => {
    const id = await challenge({ ...quota(1), startTime: new Date(dayStart - 29 * DAY).toISOString() });
    await prisma.competitionParticipant.updateMany({
      where: { competitionId: id },
      data: { joinedAt: new Date(dayStart - 29 * DAY) },
    });
    for (let daysBack = 0; daysBack < 30; daysBack++) await both(id, daysBack);
    await new Promise((r) => setTimeout(r, 100));
    const before = logReads;
    expect((await recap()).streak).toEqual({ days: 30, broken: false });
    await new Promise((r) => setTimeout(r, 100));
    expect(logReads - before).toBe(1);
  });
});

describe('roasts', () => {
  const roast = (who: Member, target: Member, text = 'Zero reps. Bold strategy.', window = day()) =>
    call(who, 'POST', `/api/v1/guilds/${guildId}/recap/roasts`, { ...window, targetUserId: target.id, text });
  const remove = (who: Member, id: string) =>
    call(who, 'DELETE', `/api/v1/guilds/${guildId}/recap/roasts/${id}`);
  const notes = () => prisma.notification.findMany({ where: { userId: mate.id, type: 'ROAST' } });
  const missed = () => challenge(quota(5));

  it('shows to the whole guild and notifies', async () => {
    await missed();
    const res = await roast(owner, mate);
    expect(res.statusCode, res.body).toBe(201);
    expect(res.json()).toMatchObject({ author: { id: owner.id }, text: 'Zero reps. Bold strategy.', canDelete: true });

    for (const viewer of [owner, mate]) {
      expect(row(await recap(viewer), mate).roasts).toMatchObject([
        { id: res.json().id, text: 'Zero reps. Bold strategy.', canDelete: true },
      ]);
    }
    const [note] = await notes();
    expect(note).toMatchObject({
      title: 'owner roasted you',
      body: 'Zero reps. Bold strategy.',
      data: { guildId, localDate: day().localDate, roastId: res.json().id },
    });
  });

  it('replacing keeps one and stays quiet', async () => {
    await missed();
    await roast(owner, mate, 'First');
    const again = await roast(owner, mate, 'Second');
    expect(again.statusCode, again.body).toBe(200);
    expect(row(await recap(), mate).roasts.map((r: any) => r.text)).toEqual(['Second']);
    expect((await notes()).map((n) => n.body)).toEqual(['Second']);
  });

  it('refuses', async () => {
    const id = await missed();
    await log(owner, id, 5);
    expect((await roast(owner, owner)).statusCode).toBe(400);
    expect((await roast(mate, owner)).statusCode).toBe(409);
    expect((await roast(outsider, mate)).statusCode).toBe(403);
    expect((await roast(owner, outsider)).statusCode).toBe(409);
    expect((await roast(owner, mate, 'x'.repeat(141))).statusCode).toBe(400);
    expect((await roast(owner, mate, '   ')).statusCode).toBe(400);
    expect((await roast(owner, mate, 'Too late', day(2))).statusCode).toBe(409);
    expect((await roast(owner, mate, 'Too early', day(-1))).statusCode).toBe(400);
    expect(await notes()).toEqual([]);
  });

  it('late data hides it', async () => {
    const id = await missed();
    await roast(owner, mate);
    await log(mate, id, 5);
    expect(row(await recap(), mate)).toMatchObject({ status: 'DONE', roasts: [] });
  });

  it('delete', async () => {
    await missed();
    const third = await register('third');
    await prisma.guildMember.create({ data: { guildId, userId: third.id } });
    const first = (await roast(owner, mate)).json();
    expect((await remove(third, first.id)).statusCode).toBe(403);
    expect(row(await recap(third), mate).roasts[0].canDelete).toBe(false);
    expect((await remove(mate, first.id)).statusCode).toBe(204);
    expect(row(await recap(), mate).roasts).toEqual([]);
    expect(await notes()).toEqual([]);
    expect((await remove(mate, first.id)).statusCode).toBe(404);
  });
});

describe('a member whose day is still open', () => {
  const at = (hours: number) => vi.setSystemTime(new Date(dayEnd + hours * HOUR));
  const roast = () =>
    call(owner, 'POST', `/api/v1/guilds/${guildId}/recap/roasts`, { ...day(), targetUserId: mate.id, text: 'Sleepy.' });
  beforeEach(() => vi.useFakeTimers({ toFake: ['Date'] }));
  afterEach(async () => {
    vi.useRealTimers();
    await prisma.user.update({ where: { id: mate.id }, data: { timezone: null } });
  });

  it('cannot be roasted on an unreported zone while the challenge says still going', async () => {
    const id = await challenge(quota(5, { timezone: 'Pacific/Pago_Pago' }));
    await log(owner, id, 5);
    at(2);
    expect(row(await recap(), mate)).toMatchObject({ stillGoing: true });
    expect((await roast()).statusCode).toBe(409);
  });

  it('cannot be roasted until it is over where they are', async () => {
    const id = await challenge(quota(5));
    await log(owner, id, 5);
    // Lima keeps the same clock all year: five hours behind.
    await prisma.user.update({ where: { id: mate.id }, data: { timezone: 'America/Lima' } });

    at(2);
    let body = await recap();
    expect(row(body, mate)).toMatchObject({ stillGoing: true, canRoast: false, utcOffsetMinutes: -300 });
    expect(row(body, mate).dayEndsAt).toBe(new Date(dayEnd + 5 * HOUR).toISOString());
    expect(body.score).toEqual({ done: 1, total: 1, pending: 1 });
    expect((await roast()).statusCode).toBe(400);

    at(6);
    body = await recap();
    expect(row(body, mate)).toMatchObject({ stillGoing: false, canRoast: true });
    expect(body.score).toEqual({ done: 1, total: 2, pending: 0 });
    expect((await roast()).statusCode).toBe(201);

    at(31);
    expect((await roast()).statusCode).toBe(409);
  });
});
