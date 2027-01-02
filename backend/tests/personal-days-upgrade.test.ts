import { PrismaClient, type Prisma } from '@prisma/client';
import { afterAll, beforeEach, describe, expect, it } from 'vitest';
import { refreshActiveCompetitionRulesIfNeeded } from '../src/services/competition-service.js';
import { addDays, dateIn, startOfDate } from '../src/services/day-service.js';
import { adoptPersonalDays } from '../src/services/personal-days-upgrade.js';
import { recordTimezone } from '../src/services/timezone-service.js';

// These tests delete all data: point DATABASE_URL at a throwaway database.
const prisma = new PrismaClient({
  datasources: {
    db: { url: process.env.DATABASE_URL ?? 'postgresql://guildgain:guildgain@127.0.0.1:5432/guildgain?schema=public' },
  },
});
const BOGOTA = 'America/Bogota';
const BERLIN = 'Europe/Berlin';
/** The first date: far enough back that it is over everywhere. */
const FIRST = addDays(dateIn(new Date(), 'UTC'), -3);
const utcMidnight = new Date(`${FIRST}T00:00:00Z`);

const person = (username: string, timezone: string | null) =>
  prisma.user.create({ data: { username, displayName: username, timezone } });
const log = (userId: string, recordedAt: Date, value = 50) =>
  prisma.activityLog.create({
    data: { userId, source: 'MANUAL', externalRecordId: crypto.randomUUID(), metricType: 'REPS', value, recordedAt },
  });
const legacy = (userIds: string[], extra: Partial<Prisma.CompetitionUncheckedCreateInput> = {}, rules = {}) =>
  prisma.competition.create({
    data: {
      creatorId: userIds[0]!, name: 'Pushups', sportCategory: 'STRENGTH', metricType: 'REPS',
      winCondition: 'DAILY_QUOTA_STREAK', status: 'ACTIVE', startTime: utcMidnight,
      endTime: new Date(utcMidnight.getTime() + 7 * 86_400_000), createdAt: utcMidnight,
      rulesConfig: {
        timezone: BOGOTA, cadence: 'DAILY', eliminateOnMiss: true,
        progression: { type: 'FIXED', baseTarget: 50 }, ...rules,
      },
      participants: { create: userIds.map((userId) => ({ userId, joinedAt: utcMidnight })) },
      ...extra,
    },
  });
const row = (id: string) =>
  prisma.competition.findUniqueOrThrow({ where: { id }, include: { participants: true } });
const seat = async (id: string, userId: string) => (await row(id)).participants.find((p) => p.userId === userId)!;
/** [hour]:00 on the [n]th date of the challenge in [zone]. */
const at = (n: number, hour: number, zone: string) =>
  new Date(startOfDate(addDays(FIRST, n), zone).getTime() + hour * 3_600_000);

beforeEach(async () => {
  await prisma.competition.deleteMany();
  await prisma.user.deleteMany();
});
afterAll(() => prisma.$disconnect());

describe('challenges already running', () => {
  it('drops the evening before the first date and the miss it caused', async () => {
    const [ana, ben] = [await person('ana', BOGOTA), await person('ben', BERLIN)];
    for (const n of [0, 1, 2]) {
      await log(ana.id, at(n, 20, BOGOTA));
      await log(ben.id, at(n, 8, BERLIN));
    }
    const c = await legacy([ana.id, ben.id]);
    await refreshActiveCompetitionRulesIfNeeded(prisma, await row(c.id));
    expect(await seat(c.id, ana.id)).toMatchObject({ missedPeriods: 1, isEliminated: true });

    expect(await adoptPersonalDays(prisma, null)).toBe(1);
    const after = await row(c.id);
    expect([after.startDate, after.endDate]).toEqual([FIRST, addDays(FIRST, 6)]);
    expect(after.endTime).toEqual(startOfDate(addDays(FIRST, 7), BOGOTA));
    for (const who of [ana, ben]) {
      expect(await seat(c.id, who.id)).toMatchObject({ completedPeriods: 3, missedPeriods: 0, isEliminated: false });
    }
    expect(await adoptPersonalDays(prisma, null)).toBe(0);
  });

  it('still counts a real miss', async () => {
    const ana = await person('ana', BOGOTA);
    await log(ana.id, at(0, 20, BOGOTA));
    await log(ana.id, at(2, 20, BOGOTA));
    const c = await legacy([ana.id], {}, { eliminateOnMiss: false });
    await adoptPersonalDays(prisma, null);
    expect(await seat(c.id, ana.id)).toMatchObject({ completedPeriods: 2, missedPeriods: 1 });
  });

  it('counts the first hour after midnight east of UTC', async () => {
    const ben = await person('ben', BERLIN);
    await log(ben.id, new Date(at(0, 0, BERLIN).getTime() + 60_000));
    const c = await legacy([ben.id], {}, { eliminateOnMiss: false });
    await adoptPersonalDays(prisma, null);
    expect((await seat(c.id, ben.id)).completedPeriods).toBe(1);
  });

  it('keeps logged days where they were after flying home', async () => {
    const ana = await person('ana', BOGOTA);
    // 20:00 in Bogota is already the next date in Berlin.
    await log(ana.id, at(0, 20, BOGOTA));
    const c = await legacy([ana.id]);
    await adoptPersonalDays(prisma, null);
    await recordTimezone(prisma, await prisma.user.findUniqueOrThrow({ where: { id: ana.id } }), BERLIN);
    expect((await prisma.activityLog.findFirstOrThrow()).localDate).toBe(FIRST);
    expect((await row(c.id)).startDate).toBe(FIRST);
  });

  it('dates logs once a phone first says where it is', async () => {
    const ben = await person('ben', null);
    await log(ben.id, at(1, 1, BERLIN));
    await legacy([ben.id]);
    await adoptPersonalDays(prisma, null);
    expect((await prisma.activityLog.findFirstOrThrow()).localDate).toBeNull();
    await recordTimezone(prisma, ben, BERLIN);
    expect((await prisma.activityLog.findFirstOrThrow()).localDate).toBe(addDays(FIRST, 1));
  });

  it("keeps the creator's date for one started at another time", async () => {
    const ana = await person('ana', BOGOTA);
    const startTime = at(0, 21, BOGOTA);
    const c = await legacy([ana.id], { startTime, endTime: new Date(startTime.getTime() + 7 * 86_400_000) });
    await adoptPersonalDays(prisma, null);
    expect(await row(c.id)).toMatchObject({ startDate: FIRST, startTime });
  });

  it('leaves races, short, finished and undated challenges alone', async () => {
    const ana = await person('ana', BOGOTA);
    const now = Date.now();
    await legacy([ana.id], { winCondition: 'FIRST_TO_GOAL', targetValue: 1000 });
    await legacy([ana.id], { startTime: new Date(now - 3_600_000), endTime: new Date(now + 3_600_000) });
    await legacy([ana.id], { endTime: new Date(now - 60_000) });
    await legacy([ana.id], { status: 'COMPLETED' });
    await legacy([ana.id], {}, { cadence: 'NONE', eliminateOnMiss: false });
    expect(await adoptPersonalDays(prisma, null)).toBe(0);
  });
});
