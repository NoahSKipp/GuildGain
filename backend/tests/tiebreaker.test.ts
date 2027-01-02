import { PrismaClient } from '@prisma/client';
import type { FastifyInstance } from 'fastify';
import { afterAll, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { buildApp } from '../src/app.js';
import { loadEnv } from '../src/config/env.js';
import { settleCompetition } from '../src/services/competition-service.js';
import { invalidateServerSettingsCache } from '../src/services/server-settings-service.js';
import { advanceDueTiebreakers } from '../src/services/tiebreaker-service.js';

// These tests delete all data: point DATABASE_URL at a throwaway database.
const DATABASE_URL =
  process.env.DATABASE_URL ?? 'postgresql://guildgain:guildgain@127.0.0.1:5432/guildgain?schema=public';
const REDIS_URL = process.env.REDIS_URL ?? 'redis://127.0.0.1:6379';
const HOUR = 3_600_000;
const later = (hours: number) => new Date(Date.now() + hours * HOUR);

interface Member { token: string; id: string }
let prisma: PrismaClient;
let app: FastifyInstance;
let a: Member, b: Member, c: Member, d: Member, outsider: Member;

const call = (who: Member, method: 'GET' | 'POST' | 'PATCH', url: string, payload?: object) =>
  app.inject({ method, url: `/api/v1/competitions${url}`, payload, headers: { authorization: `Bearer ${who.token}` } });

async function register(username: string): Promise<Member> {
  const res = await app.inject({
    method: 'POST', url: '/api/v1/auth/local/register',
    payload: { username, displayName: username, password: 'test-password-1' },
  });
  expect(res.statusCode).toBe(201);
  return { token: res.json().accessToken, id: res.json().user.id };
}

/** A finished challenge where [tied] all cleared one day and the rest of the four cleared none. */
async function tie(tied: Member[], extra: Record<string, unknown> = {}): Promise<string> {
  const res = await call(a, 'POST', '', {
    name: 'Pushups', sportCategory: 'STRENGTH', metricType: 'REPS', winCondition: 'DAILY_QUOTA_STREAK',
    rulesConfig: { timezone: 'UTC', cadence: 'DAILY', exerciseFilter: 'pushup', progression: { type: 'FIXED', baseTarget: 10 } },
    startTime: later(-48).toISOString(), endTime: later(24).toISOString(), invitedUserIds: [b.id, c.id, d.id],
    tiebreakerEnabled: true, ...extra,
  });
  expect(res.statusCode, res.body).toBe(201);
  const id = res.json().id as string;
  await prisma.competitionParticipant.updateMany({ where: { competitionId: id }, data: { stakeAcceptedAt: new Date() } });
  for (const who of [a, b, c, d]) await log(who, id, tied.includes(who) ? 10 + tied.indexOf(who) : 1, later(-24));
  await settleCompetition(prisma, null, id);
  return id;
}
const log = (who: Member, competitionId: string, value: number, recordedAt: Date) =>
  prisma.activityLog.create({
    data: { userId: who.id, competitionId, source: 'MANUAL', externalRecordId: crypto.randomUUID(), metricType: 'REPS', value, recordedAt },
  });
const view = async (who: Member, id: string) => (await call(who, 'GET', `/${id}`)).json();
const vote = (who: Member, id: string, phase: string, choices: string[], round = 1) =>
  call(who, 'POST', `/${id}/tiebreaker/vote`, { phase, round, choices });
const suggest = (who: Member, id: string, rule: object | null) =>
  call(who, 'POST', `/${id}/tiebreaker/suggestion`, { rule });
const xp = async (id: string) => {
  const rows = await prisma.competitionParticipant.findMany({ where: { competitionId: id } });
  return Object.fromEntries(rows.map((r) => [r.userId, [r.finalRank, r.xpAwarded]]));
};
const MOST = { type: 'MOST', metricType: 'REPS', exercise: 'pushups', days: 1 };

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
  [a, b, c, d, outsider] = (await Promise.all(['anna', 'ben', 'cleo', 'dan', 'eve'].map(register))) as [Member, Member, Member, Member, Member];
});
beforeEach(async () => {
  await prisma.competition.deleteMany();
  await prisma.activityLog.deleteMany();
  await prisma.notification.deleteMany();
});
afterAll(async () => {
  await app?.close();
  await prisma?.$disconnect();
});

describe('tiebreaker', () => {
  it('goes from a tie to one winner, and only then pays', async () => {
    const id = await tie([a, b, c, d]);
    let page = await view(a, id);
    expect(page.status).toBe('COMPLETED');
    expect(page.tiebreaker).toMatchObject({ phase: 'CONSENT', needed: 3, isPlayer: true, answeredIds: [] });
    expect(page.participants.map((p: { xpAwarded: number }) => p.xpAwarded)).toEqual([0, 0, 0, 0]);
    expect(page.winnerUserId).toBeNull();

    await vote(a, id, 'CONSENT', ['YES']);
    await vote(b, id, 'CONSENT', ['YES']);
    expect((await vote(d, id, 'CONSENT', ['NO'])).json().phase).toBe('CONSENT');
    expect((await vote(c, id, 'CONSENT', ['YES'])).json().phase).toBe('SUGGEST');

    await suggest(a, id, MOST);
    await suggest(b, id, MOST); // the same idea is merged
    await suggest(c, id, { type: 'CUSTOM', text: 'Coin flip', days: 1 });
    expect((await suggest(d, id, null)).json().phase).toBe('VOTE');
    page = await view(a, id);
    const options = page.tiebreaker.options as Array<{ id: string; label: string; votes: number | null }>;
    expect(options.map((o) => o.label)).toEqual([
      'Split evenly, no tiebreaker', 'Most reps of pushups in 1 day', 'Coin flip (1 day to do it, then you vote on who won)',
    ]);
    const [, most, coin] = options as [never, { id: string }, { id: string }];
    await vote(a, id, 'VOTE', [most.id, coin.id]);
    await vote(b, id, 'VOTE', [most.id]);
    // Open votes stay secret.
    const secret = (await view(c, id)).tiebreaker;
    expect(secret.answeredIds).toHaveLength(2);
    expect(secret.options.every((o: { votes: number | null }) => o.votes === null)).toBe(true);
    expect(secret.myChoices).toEqual([]);
    await vote(c, id, 'VOTE', [coin.id]);
    expect((await vote(d, id, 'VOTE', [most.id])).json().phase).toBe('PLAY');

    const { playStart } = (await view(a, id)).tiebreaker;
    const at = (h: number) => new Date(new Date(playStart).getTime() + h * HOUR);
    await log(b, id, 30, at(2));
    await log(a, id, 20, at(3));
    await advanceDueTiebreakers(prisma, null, at(23));
    expect((await xp(id))[b.id]).toEqual([null, 0]);
    await Promise.all([advanceDueTiebreakers(prisma, null, at(24)), advanceDueTiebreakers(prisma, null, at(24))]);

    const paid = await xp(id);
    const pool = Object.values(paid).reduce((sum, [, x]) => sum + x!, 0);
    expect(paid[b.id]).toEqual([1, Math.round((await view(a, id)).calculatedXpPool * 0.75)]);
    expect([a, c, d].map((m) => paid[m.id]![0])).toEqual([2, 2, 2]);
    expect(new Set([a, c, d].map((m) => paid[m.id]![1])).size).toBe(1);
    expect(pool).toBeGreaterThan(0);
    expect(await prisma.xpLedger.count({ where: { competitionId: id } })).toBe(4); // paid once
    expect((await view(a, id)).tiebreaker).toMatchObject({ phase: 'DONE', outcome: 'ben won the tiebreaker.', winnerIds: [b.id] });
  });

  it('plays each date out where the player is, and waits for the last one', async () => {
    // Lima keeps the same clock all year: five hours behind.
    await prisma.user.update({ where: { id: b.id }, data: { timezone: 'America/Lima' } });
    try {
      const id = await tie([a, b]);
      await vote(a, id, 'CONSENT', ['YES']);
      await vote(b, id, 'CONSENT', ['YES']);
      await suggest(a, id, MOST);
      await suggest(b, id, null);
      const most = (await view(a, id)).tiebreaker.options[1].id;
      await vote(a, id, 'VOTE', [most]);
      expect((await vote(b, id, 'VOTE', [most])).json().phase).toBe('PLAY');

      const { playDate } = await prisma.tiebreaker.findUniqueOrThrow({ where: { competitionId: id } });
      const day = new Date(`${playDate}T00:00:00.000Z`);
      const at = (h: number) => new Date(day.getTime() + h * HOUR);
      expect((await view(a, id)).tiebreaker.playStart).toBe(day.toISOString());
      expect((await view(b, id)).tiebreaker.playStart).toBe(at(5).toISOString());

      await log(a, id, 20, at(12));
      // Already tomorrow in UTC, still that evening in Lima.
      const late = await log(b, id, 50, at(27));
      await prisma.activityLog.update({ where: { id: late.id }, data: { localDate: playDate } });
      await advanceDueTiebreakers(prisma, null, at(24.5));
      expect((await view(a, id)).tiebreaker.phase).toBe('PLAY');
      await advanceDueTiebreakers(prisma, null, at(29));
      expect((await view(a, id)).tiebreaker).toMatchObject({ phase: 'DONE', winnerIds: [b.id] });
    } finally {
      await prisma.user.update({ where: { id: b.id }, data: { timezone: null } });
    }
  });

  it('splits evenly when too few want it, or nobody answers', async () => {
    const refused = await tie([a, b]);
    expect((await vote(a, refused, 'CONSENT', ['NO'])).json().phase).toBe('DONE');
    const paid = await xp(refused);
    expect(paid[a.id]).toEqual(paid[b.id]);
    expect(paid[a.id]![0]).toBe(1);

    const ignored = await tie([a, b, c]);
    await vote(a, ignored, 'CONSENT', ['YES']);
    await advanceDueTiebreakers(prisma, null, later(47));
    expect((await view(a, ignored)).tiebreaker.phase).toBe('CONSENT');
    await advanceDueTiebreakers(prisma, null, later(49));
    expect((await view(a, ignored)).tiebreaker).toMatchObject({ phase: 'DONE' });
  });

  it('needs everyone when money is at stake, and then the loser owes', async () => {
    const id = await tie([a, b, c, d], { stakeType: 'MONEY', stakeAmount: 10, stakeCurrency: 'EUR' });
    for (const who of [a, b, c]) expect((await vote(who, id, 'CONSENT', ['YES'])).json().phase).toBe('CONSENT');
    expect((await vote(d, id, 'CONSENT', ['YES'])).json().phase).toBe('SUGGEST');
    for (const who of [b, c, d]) await suggest(who, id, null);
    expect((await suggest(a, id, { type: 'CUSTOM', text: 'Best form on video', days: 2 })).json().phase).toBe('VOTE');
    const option = (await view(a, id)).tiebreaker.options[1].id;
    for (const who of [a, b, c, d]) await vote(who, id, 'VOTE', [option]);
    expect((await view(a, id)).tiebreaker).toMatchObject({ phase: 'JUDGE', needed: 3 });
    await vote(a, id, 'JUDGE', [a.id]);
    await vote(b, id, 'JUDGE', [c.id]);
    await vote(c, id, 'JUDGE', [c.id]);
    expect((await vote(d, id, 'JUDGE', [b.id])).json().phase).toBe('JUDGE');
    // People may change their mind until it closes.
    expect((await vote(d, id, 'JUDGE', [c.id])).json().phase).toBe('DONE');
    const page = await view(a, id);
    expect(page.settlement).toHaveLength(3);
    expect(page.settlement.every((l: { toUserId: string; amount: number }) => l.toUserId === c.id && l.amount === 10)).toBe(true);
  });

  it('repeats a tied vote with the top options, then splits', async () => {
    const id = await tie([a, b]);
    for (const who of [a, b]) await vote(who, id, 'CONSENT', ['YES']);
    await suggest(a, id, MOST);
    await suggest(b, id, { ...MOST, days: 2 });
    const [split, one, two] = (await view(a, id)).tiebreaker.options.map((o: { id: string }) => o.id);
    for (const round of [1, 2, 3]) {
      expect((await vote(a, id, 'VOTE', [one], round)).statusCode).toBe(200);
      if (round === 2) {
        const open = (await view(a, id)).tiebreaker;
        expect(open.options.map((o: { active: boolean; votes: number }) => [o.active, o.votes])).toEqual([[false, 0], [true, 1], [true, 1]]);
        expect((await vote(b, id, 'VOTE', [split], 2)).statusCode).toBe(400);
        expect((await vote(b, id, 'VOTE', [two], 1)).statusCode).toBe(409);
      }
      await vote(b, id, 'VOTE', [two], round);
    }
    const page = await view(a, id);
    expect(page.tiebreaker).toMatchObject({ phase: 'DONE', outcome: 'The vote tied 3 times. 1st place is shared.' });
    expect(page.participants.slice(0, 2).map((p: { rank: number }) => p.rank)).toEqual([1, 1]);
  });

  it('is for the tied players only', async () => {
    const id = await tie([a, b]);
    expect((await vote(c, id, 'CONSENT', ['YES'])).statusCode).toBe(403);
    expect((await vote(outsider, id, 'CONSENT', ['YES'])).statusCode).toBe(403);
    expect((await vote(a, id, 'CONSENT', ['MAYBE'])).statusCode).toBe(400);
    expect((await suggest(a, id, MOST)).statusCode).toBe(409);
    expect((await suggest(a, id, { type: 'SPLIT' })).statusCode).toBe(400);
    expect((await view(c, id)).tiebreaker.isPlayer).toBe(false);
  });

  it('is skipped when switched off or when there is one winner', async () => {
    const off = await tie([a, b], { tiebreakerEnabled: false });
    expect((await view(a, off)).tiebreaker).toBeNull();
    expect((await xp(off))[a.id]![0]).toBe(1);
    const clear = await tie([a]);
    expect((await view(a, clear)).tiebreaker).toBeNull();
    expect((await view(a, clear)).winnerUserId).toBe(a.id);
  });

  it('survives a player deleting their account', async () => {
    const extra = await register('fay');
    const id = await tie([a, b]);
    await prisma.competitionParticipant.create({ data: { competitionId: id, userId: extra.id, completedPeriods: 1, currentValue: 10 } });
    await prisma.tiebreaker.update({ where: { competitionId: id }, data: { playerIds: [a.id, extra.id] } });
    await prisma.user.delete({ where: { id: extra.id } });
    await advanceDueTiebreakers(prisma, null, later(49));
    expect((await view(a, id)).tiebreaker.phase).toBe('DONE');
  });

  it('can be switched on for a running challenge by its creator, who tells the others', async () => {
    const res = await call(a, 'POST', '', {
      name: 'Running', sportCategory: 'STRENGTH', metricType: 'REPS', winCondition: 'MOST_IN_TIMEFRAME', invitedUserIds: [b.id],
    });
    const id = res.json().id;
    expect(res.json().tiebreakerEnabled).toBe(false);
    expect((await call(b, 'PATCH', `/${id}/tiebreaker`, { enabled: true })).statusCode).toBe(403);
    for (let i = 0; i < 2; i++) expect((await call(a, 'PATCH', `/${id}/tiebreaker`, { enabled: true })).statusCode).toBe(200);
    expect((await view(b, id)).tiebreakerEnabled).toBe(true);
    const notes = await prisma.notification.findMany();
    expect(notes.map((n) => [n.userId, n.type])).toEqual([[b.id, 'TIEBREAKER']]);
    await settleCompetition(prisma, null, id);
    expect((await call(a, 'PATCH', `/${id}/tiebreaker`, { enabled: false })).statusCode).toBe(409);
  });
});
