import { PrismaClient } from '@prisma/client';
import type { FastifyInstance } from 'fastify';
import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import { buildApp } from '../src/app.js';
import { loadEnv } from '../src/config/env.js';
import { calendarFor } from '../src/services/calendar-service.js';
import { settleIfDue } from '../src/services/competition-service.js';
import { addDays, dateIn, startOfDate } from '../src/services/day-service.js';
import { competitionRulesConfigSchema, evaluateParticipantLogs } from '../src/services/rules-engine.js';
import { invalidateServerSettingsCache } from '../src/services/server-settings-service.js';
import { recordTimezone } from '../src/services/timezone-service.js';
import { recordActivityStreak } from '../src/services/streak-service.js';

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

const challenge = async (who: Member, extra: Record<string, unknown>) => {
  const res = await call(who, 'POST', '/competitions', {
    name: 'Pushups', sportCategory: 'STRENGTH', metricType: 'REPS', winCondition: 'DAILY_QUOTA_STREAK',
    rulesConfig: { timezone: 'UTC', cadence: 'DAILY', progression: { type: 'FIXED', baseTarget: 10 } }, ...extra,
  });
  expect(res.statusCode, res.body).toBe(201);
  return res.json().id as string;
};
const row = (id: string) => prisma.competition.findUniqueOrThrow({ where: { id } });
const seat = (id: string, who: Member) =>
  prisma.competitionParticipant.findUniqueOrThrow({ where: { competitionId_userId: { competitionId: id, userId: who.id } } });
/** 00:00 UTC, [days] from today. */
const day = (days: number) => new Date(Math.floor(Date.now() / 86_400_000 + days) * 86_400_000);

describe("each participant's calendar", () => {
  it('ends the challenge when the last player has had their last date', async () => {
    const [utc, newYork] = [await register('ada'), await register('bea')];
    await call(utc, 'GET', '/activities/me', undefined, 'UTC');
    await call(newYork, 'GET', '/activities/me', undefined, 'America/New_York');
    const start = day(30);
    const id = await challenge(utc, { startTime: start.toISOString(), durationHours: 168, invitedUserIds: [newYork.id] });
    const c = await row(id);
    expect([c.startDate, c.endDate]).toEqual([dateIn(start, 'UTC'), addDays(c.startDate!, 6)]);
    expect(c.endTime).toEqual(startOfDate(addDays(c.startDate!, 7), 'America/New_York'));
    expect(c.startTime).toEqual(start);
  });

  it('keeps one clock for races and short challenges', async () => {
    const who = await register('cyd');
    const race = await challenge(who, { winCondition: 'FIRST_TO_GOAL', targetValue: 100 });
    const short = await challenge(who, { durationHours: 12 });
    expect([(await row(race)).startDate, (await row(short)).startDate]).toEqual([null, null]);
  });

  it('skips a date already over where an invited player is', async () => {
    const [creator, ahead] = [await register('dee'), await register('eli')];
    await call(creator, 'GET', '/activities/me', undefined, 'Pacific/Pago_Pago');
    await call(ahead, 'GET', '/activities/me', undefined, 'Pacific/Kiritimati');
    // The two are always at least a date apart.
    // Dates run from the creator's zone, as the app sends it.
    const id = await challenge(creator, {
      invitedUserIds: [ahead.id],
      rulesConfig: { timezone: 'Pacific/Pago_Pago', cadence: 'DAILY', progression: { type: 'FIXED', baseTarget: 10 } },
    });
    expect((await seat(id, ahead)).skippedDates).toContain((await row(id)).startDate);
    expect((await seat(id, creator)).skippedDates).toEqual([]);
  });

  /** A phone report from [zone] at [hours] after 00:00 UTC of a date three days out. */
  const report = async (who: Member, zone: string, hours: number) => {
    const user = await prisma.user.findUniqueOrThrow({ where: { id: who.id } });
    await recordTimezone(prisma, user, zone, new Date(day(3).getTime() + hours * 3_600_000));
  };
  const D = (days = 0) => addDays(dateIn(day(3), 'UTC'), days);
  const span = (id: string) =>
    prisma.competition.update({ where: { id }, data: { startDate: D(-3), endDate: D(6) } });

  it('skips the dates jumped over flying east and never reopens one flying west', async () => {
    const who = await register('fay');
    await report(who, 'Pacific/Pago_Pago', 9);
    const id = await challenge(who, { durationHours: 240 });
    await span(id);
    const fly = async (zone: string) => {
      await report(who, zone, 10);
      return seat(id, who);
    };
    expect((await fly('Pacific/Kiritimati')).skippedDates).toEqual([D()]);
    const closed = [(await fly('Pacific/Pago_Pago')).closedThrough!];
    closed.push((await fly('Pacific/Kiritimati')).closedThrough!);
    closed.push((await fly('Pacific/Pago_Pago')).closedThrough!);
    expect(closed).toEqual([...closed].sort());
    expect((await seat(id, who)).skippedDates).toEqual([D()]);
  });

  it('forgives a date spent in the air and keeps the day streak', async () => {
    const who = await register('nan');
    // 22:00 on the eve in Los Angeles, then 08:00 two dates on in Auckland.
    await report(who, 'America/Los_Angeles', 6);
    const id = await challenge(who, { durationHours: 240 });
    await span(id);
    await prisma.user.update({ where: { id: who.id }, data: { currentStreak: 3, lastActivityDate: new Date(D(-1)) } });
    await report(who, 'Pacific/Auckland', 19);
    expect((await seat(id, who)).skippedDates).toEqual([D()]);
    await recordActivityStreak(prisma, who.id, D(1));
    expect((await prisma.user.findUniqueOrThrow({ where: { id: who.id } })).currentStreak).toBe(4);
  });

  const inZone = (timezone: string) => ({
    rulesConfig: { timezone, cadence: 'DAILY', progression: { type: 'FIXED', baseTarget: 10 } },
  });

  it("does not close a date from the creator's zone on a first report", async () => {
    const [creator, west] = [await register('ora'), await register('pim')];
    const id = await challenge(creator, { invitedUserIds: [west.id], ...inZone('Pacific/Kiritimati') });
    await call(west, 'GET', '/activities/me', undefined, 'Pacific/Pago_Pago');
    expect((await seat(id, west)).closedThrough).toBeNull();
  });

  it('skips the dates already over on a first report from further east', async () => {
    const [creator, east] = [await register('quin'), await register('rex')];
    const id = await challenge(creator, { invitedUserIds: [east.id], ...inZone('Pacific/Pago_Pago') });
    await call(east, 'GET', '/activities/me', undefined, 'Pacific/Kiritimati');
    expect((await seat(id, east)).skippedDates).toContain((await row(id)).startDate);
    expect((await seat(id, east)).closedThrough).toBeNull();
  });

  it('stores a target for the dates it actually runs', async () => {
    const who = await register('sol');
    const start = new Date(day(5).getTime() + 15 * 3_600_000);
    const id = await challenge(who, {
      winCondition: 'GOAL_COMPLETION', startTime: start.toISOString(), durationHours: 168,
      rulesConfig: { timezone: 'UTC', cadence: 'WEEKLY', progression: { type: 'FIXED', baseTarget: 10 } },
    });
    expect((await row(id)).targetValue).toBe(10);
    const preview = await call(who, 'POST', '/competitions/preview-xp', {
      sportCategory: 'STRENGTH', metricType: 'REPS', winCondition: 'GOAL_COMPLETION', durationHours: 168,
      activeParticipants: 2, startTime: start.toISOString(),
      endTime: new Date(start.getTime() + 168 * 3_600_000).toISOString(),
      rulesConfig: { timezone: 'UTC', cadence: 'WEEKLY', progression: { type: 'FIXED', baseTarget: 10 } },
    });
    expect(preview.json().schedulePreview, preview.body).toMatchObject({ cumulativeTarget: 10 });
  });

  it('shows no quota or clock on a date the player does not have', async () => {
    const who = await register('tam');
    await call(who, 'GET', '/activities/me', undefined, 'UTC');
    const id = await challenge(who, { durationHours: 168 });
    const seen = async (from: number, to: number) => {
      await prisma.competition.update({
        where: { id },
        data: { startDate: dateIn(day(from), 'UTC'), endDate: dateIn(day(to), 'UTC') },
      });
      return (await call(who, 'GET', `/competitions/${id}`)).json();
    };
    const over = await seen(-6, -1);
    expect(over.currentPeriod).toBeNull();
    expect(over.participants[0].dayEndsAt).toBeUndefined();
    expect((await seen(1, 6)).currentPeriod).toBeNull();
    expect((await seen(0, 6)).currentPeriod).not.toBeNull();
  });

  it('keeps the shared clock when nothing says which zone', async () => {
    const who = await register('uma');
    const res = await call(who, 'POST', '/competitions', {
      name: 'Most', sportCategory: 'STRENGTH', metricType: 'REPS', winCondition: 'MOST_IN_TIMEFRAME',
      durationHours: 168, rulesConfig: null,
    });
    expect(res.statusCode, res.body).toBe(201);
    expect((await row(res.json().id)).startDate).toBeNull();
  });

  it('does not settle before the end has moved into the past', async () => {
    const who = await register('gus');
    const id = await challenge(who, { durationHours: 48 });
    await settleIfDue(prisma, null, id, new Date((await row(id)).endTime.getTime() - 3_600_000));
    expect((await row(id)).status).toBe('ACTIVE');
    await settleIfDue(prisma, null, id, (await row(id)).endTime);
    expect((await row(id)).status).toBe('COMPLETED');
  });
});

const rules = competitionRulesConfigSchema.parse({ cadence: 'DAILY', timezone: 'UTC', progression: { type: 'FIXED', baseTarget: 10 } });
const NY = 'America/New_York';
const evaluate = (
  zone: string, now: string,
  { logs = [] as { localDate: string; recordedAt: Date }[], closedThrough = null as string | null, skippedDates = [] as string[] } = {},
) => {
  const c = {
    startDate: '2027-01-04', endDate: '2027-01-10', rulesConfig: rules,
    startTime: new Date('2027-01-04T00:00:00Z'), endTime: new Date('2027-01-11T05:00:00Z'),
  };
  return evaluateParticipantLogs({
    logs: logs.map((l) => ({ ...l, metricType: 'REPS' as const, value: 10, competitionId: null })),
    competitionId: 'c', metricType: 'REPS', winCondition: 'DAILY_QUOTA_STREAK', targetValue: null,
    startTime: c.startTime, endTime: c.endTime, rules, now: new Date(now),
    calendar: calendarFor(c, { closedThrough, skippedDates }, zone, new Date(now)),
  });
};

describe('days on each calendar', () => {
  const lateLog = { localDate: '2027-01-04', recordedAt: new Date('2027-01-05T03:00:00Z') };

  it('fills the quota of the date the player was living', () => {
    expect(evaluate(NY, '2027-01-05T03:00:00Z', { logs: [lateLog] }))
      .toMatchObject({ completedPeriods: 1, currentPeriodValue: 10, currentPeriodNumber: 1 });
  });

  it('only misses a day once it is over where the player is', () => {
    expect(evaluate(NY, '2027-01-05T03:00:00Z').missedPeriods).toBe(0);
    expect(evaluate('UTC', '2027-01-05T03:00:00Z').missedPeriods).toBe(1);
  });

  it('never counts a skipped date against anyone', () => {
    expect(evaluate('UTC', '2027-01-06T03:00:00Z', { skippedDates: ['2027-01-04'] }).missedPeriods).toBe(1);
  });

  it('does not reopen a missed date after a flight west', () => {
    const after = evaluate(NY, '2027-01-05T03:00:00Z', { closedThrough: '2027-01-04' });
    expect([after.missedPeriods, after.currentPeriodNumber]).toEqual([1, 2]);
  });

  it('finds a logged day by its date when finishing it', async () => {
    const who = await register('hal');
    const id = await challenge(who, {});
    await call(who, 'POST', '/activities/manual', { metricType: 'REPS', value: 5, competitionId: id }, 'UTC');
    const today = dateIn(new Date(), 'UTC');
    // A window that misses the log's instant, as after changing zones.
    const res = await call(who, 'GET',
      `/competitions/${id}/day?localDate=${today}&dayStart=${day(-1).toISOString()}&dayEnd=${day(0).toISOString()}`);
    expect(res.json().sessionCount, res.body).toBe(1);
  });

  it('counts a streak over local dates', async () => {
    const who = await register('ivy');
    for (const recordedAt of ['2027-01-05T00:30:00Z', '2027-01-05T23:30:00Z']) {
      await call(who, 'POST', '/activities/manual', { metricType: 'REPS', value: 5, recordedAt }, NY);
    }
    expect((await prisma.user.findUniqueOrThrow({ where: { id: who.id } })).currentStreak).toBe(2);
  });
});

describe('what others get to see', () => {
  it("shows a player's offset and never their zone", async () => {
    const [creator, viewer] = [await register('ingrid'), await register('june')];
    await call(creator, 'GET', '/activities/me', undefined, 'Europe/Berlin');
    await call(viewer, 'GET', '/activities/me', undefined, 'America/New_York');
    const id = await challenge(creator, {
      startTime: '2027-01-03T23:00:00Z', durationHours: 168, invitedUserIds: [viewer.id], saveAsTemplate: true,
      rulesConfig: { timezone: 'Europe/Berlin', cadence: 'DAILY', progression: { type: 'FIXED', baseTarget: 10 } },
    });
    await prisma.competition.update({ where: { id }, data: { startDate: '2027-01-04', endDate: '2027-01-10' } });

    const detail = await call(viewer, 'GET', `/competitions/${id}`);
    const list = await call(viewer, 'GET', '/competitions');
    const templates = await call(viewer, 'GET', '/templates');
    for (const res of [detail, list, templates]) {
      expect(res.statusCode, res.body).toBe(200);
      expect(res.body).not.toContain('Europe/Berlin');
    }
    expect(detail.json()).toMatchObject({ personalDays: true, endTime: '2027-01-11T05:00:00.000Z' });
    expect(detail.json().rulesConfig.timezone).toBe('America/New_York');
    const them = detail.json().participants.find((p: any) => p.userId === creator.id);
    expect(them.utcOffsetMinutes).toBe(60);
    const stored = await prisma.competitionTemplate.findFirstOrThrow({ where: { creatorId: creator.id } });
    expect(JSON.stringify(stored.rulesConfig)).not.toContain('Europe/Berlin');

    const patch = (target: string) =>
      call(creator, 'PATCH', `/competitions/${target}/timezone`, { timezone: 'Europe/Paris' });
    const refused = await patch(id);
    expect([refused.statusCode, refused.json().message]).toEqual([409, "This challenge follows each player's own clock."]);
    const race = await challenge(creator, { winCondition: 'FIRST_TO_GOAL', targetValue: 100 });
    expect((await patch(race)).statusCode).toBe(200);
  });

  it("gives others only an offset for a race on the creator's clock", async () => {
    const [creator, viewer] = [await register('vera'), await register('wade')];
    await call(viewer, 'GET', '/activities/me', undefined, 'America/New_York');
    const id = await challenge(creator, {
      winCondition: 'FIRST_TO_GOAL', targetValue: 100, invitedUserIds: [viewer.id],
      rulesConfig: { timezone: 'Africa/Lagos', cadence: 'DAILY', progression: { type: 'FIXED', baseTarget: 10 } },
    });
    for (const url of [`/competitions/${id}`, '/competitions']) {
      expect((await call(viewer, 'GET', url)).body).not.toContain('Africa/Lagos');
    }
    expect((await call(viewer, 'GET', `/competitions/${id}`)).json().rulesConfig.timezone).toBe('+01:00');
    expect((await call(creator, 'GET', `/competitions/${id}`)).json().rulesConfig.timezone).toBe('Africa/Lagos');
  });
});
