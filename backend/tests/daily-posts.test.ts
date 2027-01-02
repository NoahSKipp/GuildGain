import fs from 'node:fs/promises';
import os from 'node:os';
import path from 'node:path';
import { MetricType, PrismaClient } from '@prisma/client';
import { recalculateParticipantProgress } from '../src/services/competition-service.js';
import { dateIn } from '../src/services/day-service.js';
import type { FastifyInstance } from 'fastify';
import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import { settleCompetition } from '../src/services/competition-service.js';
import { seedPresets } from '../prisma/seed.js';
import { buildApp } from '../src/app.js';
import { loadEnv } from '../src/config/env.js';
import { invalidateServerSettingsCache } from '../src/services/server-settings-service.js';

// These tests delete all data: point DATABASE_URL at a throwaway database.
const DATABASE_URL =
  process.env.DATABASE_URL ?? 'postgresql://guildgain:guildgain@127.0.0.1:5432/guildgain?schema=public';
const REDIS_URL = process.env.REDIS_URL ?? 'redis://127.0.0.1:6379';
const HOUR = 3_600_000;
/** Database queries made so far, to show a page costs the same however many posts it has. */
let queries = 0;
/** Reads of the activity log, to show a page loads it only once. */
let logReads = 0;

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

const iso = (offsetMs: number) => new Date(Date.now() + offsetMs).toISOString();

/** A 24h local day that contains "now". */
function today() {
  return { localDate: iso(0).slice(0, 10), dayStart: iso(-12 * HOUR), dayEnd: iso(12 * HOUR) };
}

function call(who: Member, method: 'GET' | 'POST' | 'PATCH' | 'DELETE', url: string, payload?: object) {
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

async function createChallenge(extra: Record<string, unknown> = {}): Promise<string> {
  const res = await call(owner, 'POST', '/api/v1/competitions', {
    name: 'Morning miles',
    sportCategory: 'RUNNING',
    metricType: 'DISTANCE_KM',
    winCondition: 'MOST_IN_TIMEFRAME',
    guildId,
    startTime: iso(-48 * HOUR),
    endTime: iso(120 * HOUR),
    invitedUserIds: [mate.id],
    ...extra,
  });
  expect(res.statusCode, res.body).toBeLessThan(300);
  return res.json().id;
}

async function log(
  who: Member,
  competitionId: string,
  value: number,
  extra: Record<string, unknown> = {},
) {
  // A day already over needs the guild's approval, so such history is written straight in.
  if (typeof extra.recordedAt === 'string') return seed(who, competitionId, value, extra);
  const res = await call(who, 'POST', '/api/v1/activities/manual', {
    competitionId,
    metricType: 'DISTANCE_KM',
    value,
    ...extra,
  });
  expect(res.statusCode, res.body).toBeLessThan(300);
}

async function seed(
  who: Member,
  competitionId: string,
  value: number,
  extra: Record<string, unknown>,
) {
  const recordedAt = new Date(extra.recordedAt as string);
  const metricType = (extra.metricType ?? 'DISTANCE_KM') as MetricType;
  const { timezone } = await prisma.user.findUniqueOrThrow({ where: { id: who.id } });
  await prisma.activityLog.create({
    data: {
      userId: who.id,
      competitionId,
      source: 'MANUAL',
      externalRecordId: `seed:${crypto.randomUUID()}`,
      metricType,
      value,
      recordedAt,
      localDate: timezone ? dateIn(recordedAt, timezone) : null,
    },
  });
  await recalculateParticipantProgress(prisma, null, who.id, [metricType]);
}

function dayStatus(who: Member, competitionId: string, window = today()) {
  const query = new URLSearchParams(window).toString();
  return call(who, 'GET', `/api/v1/competitions/${competitionId}/day?${query}`);
}

function finish(who: Member, competitionId: string, body: object = {}, window = today()) {
  return call(who, 'POST', `/api/v1/competitions/${competitionId}/finish-day`, { ...window, ...body });
}

beforeAll(async () => {
  uploadDir = await fs.mkdtemp(path.join(os.tmpdir(), 'guildgain-daily-'));
  prisma = new PrismaClient({ datasources: { db: { url: DATABASE_URL } }, log: [{ emit: 'event', level: 'query' }] });
  (prisma as PrismaClient<never, 'query'>).$on('query', (event) => {
    queries++;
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

  const guild = await call(owner, 'POST', '/api/v1/guilds', { name: 'Daily crew' });
  expect(guild.statusCode, guild.body).toBeLessThan(300);
  guildId = guild.json().id;
  const joined = await call(mate, 'POST', '/api/v1/guilds/join', { inviteCode: guild.json().inviteCode });
  expect(joined.statusCode, joined.body).toBeLessThan(300);
});

afterAll(async () => {
  if (app) await app.close();
  if (prisma) await prisma.$disconnect();
  if (uploadDir) await fs.rm(uploadDir, { recursive: true, force: true });
});

describe('finishing a challenge day', () => {
  it('status before any session', async () => {
    const id = await createChallenge();
    const res = await dayStatus(owner, id);
    expect(res.statusCode, res.body).toBe(200);
    expect(res.json()).toMatchObject({ sessionCount: 0, totals: [], canFinish: false, finished: false });
  });

  it('two sessions make one post', async () => {
    const id = await createChallenge();
    await log(owner, id, 1.0);
    await log(owner, id, 0.5);
    expect((await dayStatus(owner, id)).json().canFinish).toBe(true);

    const res = await finish(owner, id, { text: 'Easy run' });
    expect(res.statusCode, res.body).toBe(201);
    expect(res.json()).toMatchObject({
      text: 'Easy run',
      sessionCount: 2,
      totals: [{ metricType: 'DISTANCE_KM', value: 1.5 }],
      author: { id: owner.id, username: 'owner' },
      guild: { id: guildId, name: 'Daily crew' },
      competition: { id, name: 'Morning miles' },
      localDate: today().localDate,
    });
  });

  it('finishing twice keeps one post', async () => {
    const id = await createChallenge();
    await log(owner, id, 1);
    const [a, b] = await Promise.all([finish(owner, id), finish(owner, id)]);
    expect([a.statusCode, b.statusCode].sort()).toEqual([200, 201]);
    const again = await finish(owner, id);
    expect(again.statusCode).toBe(200);
    expect(new Set([a.json().id, b.json().id, again.json().id]).size).toBe(1);
    expect(await prisma.guildPost.count({ where: { competitionId: id } })).toBe(1);
  });

  it('later session joins the post', async () => {
    const id = await createChallenge();
    await log(owner, id, 1);
    await log(owner, id, 1);
    await finish(owner, id);
    await log(owner, id, 0.5);
    const res = await dayStatus(owner, id);
    expect(res.json()).toMatchObject({ finished: true, canFinish: false, sessionCount: 3 });
  });

  it('winning session can still be finished', async () => {
    const id = await createChallenge({ winCondition: 'FIRST_TO_GOAL', targetValue: 1 });
    await log(owner, id, 1);
    const competition = await prisma.competition.findUniqueOrThrow({ where: { id } });
    expect(competition.status).toBe('COMPLETED');
    const res = await finish(owner, id);
    expect(res.statusCode, res.body).toBe(201);
  });

  it('just after midnight keeps the finished day', async () => {
    const id = await createChallenge();
    await log(owner, id, 2, { recordedAt: iso(-1 * HOUR) });
    const yesterday = {
      // The date at local noon, so the day is valid whatever time the tests run.
      localDate: iso(-12.5 * HOUR).slice(0, 10),
      dayStart: iso(-24.5 * HOUR),
      dayEnd: iso(-0.5 * HOUR),
    };
    const res = await finish(owner, id, {}, yesterday);
    expect(res.statusCode, res.body).toBe(201);
    expect(res.json()).toMatchObject({ localDate: yesterday.localDate, sessionCount: 1 });
  });

  it('yesterday can be finished at any time today', async () => {
    const id = await createChallenge();
    await log(owner, id, 2, { recordedAt: iso(-30 * HOUR) });
    const yesterday = {
      localDate: iso(-32 * HOUR).slice(0, 10),
      dayStart: iso(-44 * HOUR),
      dayEnd: iso(-20 * HOUR),
    };
    const res = await finish(owner, id, {}, yesterday);
    expect(res.statusCode, res.body).toBe(201);
    expect(res.json()).toMatchObject({ localDate: yesterday.localDate, sessionCount: 1 });
  });

  it('rejects bad requests', async () => {
    const id = await createChallenge();
    expect((await finish(owner, id)).statusCode).toBe(409);
    await log(owner, id, 1);
    expect((await finish(outsider, id)).statusCode).toBe(403);
    expect((await dayStatus(outsider, id)).statusCode).toBe(403);

    const long = { ...today(), dayStart: iso(-24 * HOUR), dayEnd: iso(24 * HOUR) };
    expect((await finish(owner, id, {}, long)).statusCode).toBe(400);
    // The day before yesterday.
    const stale = { localDate: iso(-38 * HOUR).slice(0, 10), dayStart: iso(-50 * HOUR), dayEnd: iso(-26 * HOUR) };
    expect((await finish(owner, id, {}, stale)).statusCode).toBe(400);
    expect((await finish(owner, id, { imageUrl: 'https://example.test/x.png' })).statusCode).toBe(400);
    const wrongDate = { ...today(), localDate: '2020-01-01' };
    expect((await finish(owner, id, {}, wrongDate)).statusCode).toBe(400);

    const solo = await createChallenge({ guildId: null, invitedUserIds: [] });
    await log(owner, solo, 1);
    expect((await finish(owner, solo)).statusCode).toBe(400);
    expect((await dayStatus(owner, solo)).json().canFinish).toBe(false);
  });

  it('counts only matching logs', async () => {
    const filtered = await createChallenge({
      metricType: 'REPS',
      rulesConfig: { exerciseFilter: 'push' },
    });
    await log(owner, filtered, 20, { metricType: 'REPS', exerciseName: 'Push-ups' });
    await log(owner, filtered, 30, { metricType: 'REPS', exerciseName: 'Squats' });
    // Logged outside any challenge (as a Health Connect sync is), so only the name can match.
    await prisma.activityLog.create({
      data: {
        userId: owner.id,
        source: 'MANUAL',
        externalRecordId: 'test:loose-squats',
        metricType: 'REPS',
        value: 99,
        metadata: { exerciseName: 'Squats' },
        recordedAt: new Date(),
      },
    });
    const res = await dayStatus(owner, filtered);
    // A named log saved against this challenge counts unless its name misses the filter,
    // matching what the leaderboard scores.
    expect(res.json()).toMatchObject({ sessionCount: 1, totals: [{ metricType: 'REPS', value: 20 }] });

    const multi = await createChallenge({
      winCondition: 'MULTI_METRIC_POINTS',
      rulesConfig: {
        metricWeights: [
          { metricType: 'DISTANCE_KM', pointsPerUnit: 10 },
          { metricType: 'ACTIVE_MINUTES', pointsPerUnit: 1 },
        ],
      },
    });
    await log(owner, multi, 2);
    await log(owner, multi, 15, { metricType: 'ACTIVE_MINUTES' });
    await log(owner, multi, 500, { metricType: 'STEPS' });
    const mixed = (await dayStatus(owner, multi)).json();
    expect(mixed.sessionCount).toBe(2);
    expect(mixed.totals).toEqual(
      expect.arrayContaining([
        { metricType: 'DISTANCE_KM', value: 2 },
        { metricType: 'ACTIVE_MINUTES', value: 15 },
      ]),
    );
    expect(mixed.totals).toHaveLength(2);
  });
});

/** A fresh challenge with one daily post by the owner. */
async function postedDay(sessions = 1, body: object = {}) {
  const competitionId = await createChallenge();
  for (let i = 1; i <= sessions; i++) await log(owner, competitionId, i);
  const res = await finish(owner, competitionId, body);
  expect(res.statusCode, res.body).toBe(201);
  return { competitionId, postId: res.json().id as string };
}

async function feedIds(who: Member): Promise<string[]> {
  const res = await call(who, 'GET', '/api/v1/feed');
  expect(res.statusCode, res.body).toBe(200);
  return res.json().posts.map((p: { id: string }) => p.id);
}

async function board(who: Member): Promise<{ id: string; text: string | null }[]> {
  const res = await call(who, 'GET', `/api/v1/guilds/${guildId}/posts?limit=100`);
  expect(res.statusCode, res.body).toBe(200);
  return res.json().posts;
}

describe('activity feed', () => {
  it('guild member sees post', async () => {
    const { competitionId, postId } = await postedDay(2, { text: 'Two laps' });
    const res = await call(mate, 'GET', '/api/v1/feed');
    expect(res.json().hidden).toBe(false);
    expect(res.json().posts[0]).toMatchObject({
      id: postId,
      text: 'Two laps',
      author: { id: owner.id, username: 'owner' },
      guild: { id: guildId, name: 'Daily crew' },
      competition: { id: competitionId, name: 'Morning miles' },
      sessionCount: 2,
      totals: [{ metricType: 'DISTANCE_KM', value: 3 }],
      sessionAmounts: [
        { metricType: 'DISTANCE_KM', value: 1 },
        { metricType: 'DISTANCE_KM', value: 2 },
      ],
    });
  });

  it('outsider sees nothing', async () => {
    const { postId } = await postedDay();
    expect(await feedIds(outsider)).toEqual([]);
    expect((await call(outsider, 'GET', `/api/v1/feed/${postId}`)).statusCode).toBe(404);
  });

  it('detail lists sessions', async () => {
    const { postId } = await postedDay(3);
    const res = await call(mate, 'GET', `/api/v1/feed/${postId}`);
    expect(res.statusCode, res.body).toBe(200);
    expect(res.json().post.id).toBe(postId);
    expect(res.json().sessions.map((s: { value: number }) => s.value)).toEqual([1, 2, 3]);
    expect(res.json().sessions[0]).toMatchObject({ metricType: 'DISTANCE_KM' });
  });

  it('deleting all sessions takes the post out', async () => {
    const emptied = await postedDay(1, { text: 'gone soon' });
    await prisma.activityLog.deleteMany({ where: { competitionId: emptied.competitionId } });
    expect(await feedIds(mate)).not.toContain(emptied.postId);
    expect((await call(mate, 'GET', `/api/v1/feed/${emptied.postId}`)).statusCode).toBe(404);
    expect((await board(mate)).map((p) => p.id)).not.toContain(emptied.postId);
  });

  it('post outlives its challenge', async () => {
    const { competitionId, postId } = await postedDay(2);
    await log(owner, competitionId, 4); // after finishing: must be kept too
    const deleted = await call(owner, 'DELETE', `/api/v1/competitions/${competitionId}`);
    expect(deleted.statusCode, deleted.body).toBeLessThan(300);

    const expected = {
      id: postId,
      competition: { id: competitionId, name: 'Morning miles' },
      sessionCount: 3,
      totals: [{ metricType: 'DISTANCE_KM', value: 7 }],
    };
    const feed = (await call(mate, 'GET', '/api/v1/feed?limit=100')).json().posts;
    expect(feed.find((p: { id: string }) => p.id === postId)).toMatchObject(expected);
    const detail = await call(mate, 'GET', `/api/v1/feed/${postId}`);
    expect(detail.statusCode, detail.body).toBe(200);
    expect(detail.json().post).toMatchObject(expected);
    expect(detail.json().sessions.map((s: { value: number }) => s.value)).toEqual([1, 2, 4]);
    expect((await board(mate)).map((p) => p.id)).toContain(postId);
  });

  it('a slow delete still finishes and keeps the post', async () => {
    const { competitionId, postId } = await postedDay();
    await prisma.$executeRawUnsafe(
      `CREATE OR REPLACE FUNCTION slow_post_update() RETURNS trigger AS $$ BEGIN PERFORM pg_sleep(6); RETURN NEW; END $$ LANGUAGE plpgsql`,
    );
    await prisma.$executeRawUnsafe(
      `CREATE TRIGGER slow_post_update BEFORE UPDATE ON "guild_posts" FOR EACH ROW EXECUTE FUNCTION slow_post_update()`,
    );
    try {
      const res = await call(owner, 'DELETE', `/api/v1/competitions/${competitionId}`);
      expect(res.statusCode).toBe(200);
      expect(await feedIds(owner)).toContain(postId);
    } finally {
      await prisma.$executeRawUnsafe(`DROP TRIGGER IF EXISTS slow_post_update ON "guild_posts"`);
      await prisma.$executeRawUnsafe(`DROP FUNCTION IF EXISTS slow_post_update()`);
    }
  }, 30_000);

  it('old posts stay reachable page by page', async () => {
    const first = await postedDay();
    const second = await postedDay();
    await prisma.guildPost.update({
      where: { id: first.postId },
      data: { createdAt: new Date(Date.now() - 800 * 24 * HOUR) },
    });

    const seen: string[] = [];
    let url = '/api/v1/feed?limit=2';
    for (let page = 0; page < 50; page++) {
      const body = (await call(mate, 'GET', url)).json();
      seen.push(...body.posts.map((p: { id: string }) => p.id));
      if (!body.nextCursor) break;
      url = `/api/v1/feed?limit=2&before=${encodeURIComponent(body.nextCursor)}`;
    }
    const everything = (await call(mate, 'GET', '/api/v1/feed?limit=100')).json();
    expect(everything.nextCursor).toBeNull();
    expect(seen).toEqual(everything.posts.map((p: { id: string }) => p.id));
    expect(seen).toContain(second.postId);
    expect(seen.at(-1)).toBe(first.postId);
    expect((await call(mate, 'GET', '/api/v1/feed?before=nonsense')).statusCode).toBe(400);
  });

  it('hidden post is only for its author', async () => {
    const { postId } = await postedDay();
    const hide = await app.inject({
      method: 'PATCH',
      url: `/api/v1/guilds/${guildId}/posts/${postId}`,
      payload: { isVisible: false },
      headers: { authorization: `Bearer ${owner.token}` },
    });
    expect(hide.statusCode, hide.body).toBe(200);
    expect(await feedIds(mate)).not.toContain(postId);
    expect(await feedIds(owner)).toContain(postId);
    expect((await call(mate, 'GET', `/api/v1/feed/${postId}`)).statusCode).toBe(404);
  });

  it('board shows daily post', async () => {
    const { postId } = await postedDay();
    const post = (await board(mate)).find((p) => p.id === postId);
    expect(post?.text).toBe('Morning miles: finished the day');
  });

  it('a longer page costs no more database queries', async () => {
    for (let i = 0; i < 4; i++) {
      const { postId } = await postedDay(2);
      await call(mate, 'POST', `/api/v1/feed/${postId}/like`);
      await call(owner, 'POST', `/api/v1/feed/${postId}/comments`, { text: 'ok' });
    }
    const cost = async (url: string) => {
      const before = queries;
      expect((await call(mate, 'GET', url)).statusCode).toBe(200);
      return queries - before;
    };
    // Query events can arrive just after the response, so settle before counting.
    await new Promise((done) => setTimeout(done, 200));
    for (const path of ['/api/v1/feed', `/api/v1/guilds/${guildId}/posts`]) {
      const one = await cost(`${path}?limit=1`);
      await new Promise((done) => setTimeout(done, 200));
      const many = await cost(`${path}?limit=5`);
      await new Promise((done) => setTimeout(done, 200));
      expect(many, path).toBeLessThanOrEqual(one);
    }
  });

  it('board setting off', async () => {
    await prisma.user.update({
      where: { id: mate.id },
      data: { preferences: { showGuildBoard: false } },
    });
    const res = await call(mate, 'GET', '/api/v1/feed');
    expect(res.json()).toEqual({ hidden: true, posts: [], nextCursor: null });
  });
});

describe('likes and comments', () => {
  const names = (likers: { displayName: string }[]) => likers.map((l) => l.displayName);
  const like = (who: Member, id: string) => call(who, 'POST', `/api/v1/feed/${id}/like`);
  const unlike = (who: Member, id: string) => call(who, 'DELETE', `/api/v1/feed/${id}/like`);
  const comment = (who: Member, id: string, text: string) =>
    call(who, 'POST', `/api/v1/feed/${id}/comments`, { text });
  const detail = async (who: Member, id: string) =>
    (await call(who, 'GET', `/api/v1/feed/${id}`)).json();

  it('likes once, shows the viewer first, and can be undone', async () => {
    const { postId } = await postedDay();
    expect((await like(owner, postId)).statusCode).toBe(200);
    await like(mate, postId);
    const again = await like(mate, postId);
    expect(again.json()).toMatchObject({ likeCount: 2, likedByMe: true });
    expect(names(again.json().topLikers)).toEqual(['mate', 'Owner']);
    expect(names((await detail(owner, postId)).post.topLikers)).toEqual(['Owner', 'mate']);
    const everyone = await call(owner, 'GET', `/api/v1/feed/${postId}/likes`);
    expect(names(everyone.json().users)).toEqual(['mate', 'Owner']);

    const undone = await unlike(mate, postId);
    expect(undone.json()).toMatchObject({ likeCount: 1, likedByMe: false });
    expect((await unlike(mate, postId)).statusCode).toBe(200);
  });

  it('comments are listed oldest first and counted', async () => {
    const { postId } = await postedDay();
    const first = await comment(mate, postId, '  Strong run  ');
    expect(first.statusCode, first.body).toBe(201);
    expect(first.json()).toMatchObject({ text: 'Strong run', canDelete: true });
    await comment(owner, postId, 'Thanks');
    const seen = await detail(mate, postId);
    expect(seen.post.commentCount).toBe(2);
    expect(seen.comments.map((c: { text: string; canDelete: boolean }) => [c.text, c.canDelete]))
      .toEqual([['Strong run', true], ['Thanks', false]]);
    expect((await comment(mate, postId, '   ')).statusCode).toBe(400);
    expect((await comment(mate, postId, 'x'.repeat(501))).statusCode).toBe(400);
  });

  it('only the commenter or the post author can delete a comment', async () => {
    const { postId } = await postedDay();
    const byOwner = (await comment(owner, postId, 'mine')).json().id;
    const byMate = (await comment(mate, postId, 'theirs')).json().id;
    const remove = (who: Member, id: string) =>
      call(who, 'DELETE', `/api/v1/feed/${postId}/comments/${id}`);
    expect((await remove(mate, byOwner)).statusCode).toBe(403);
    expect((await remove(owner, byMate)).statusCode).toBe(204);
    expect((await remove(owner, byMate)).statusCode).toBe(404);
    expect((await detail(owner, postId)).post.commentCount).toBe(1);
  });

  it('people who cannot see the post cannot touch it', async () => {
    const { postId } = await postedDay();
    expect((await like(outsider, postId)).statusCode).toBe(404);
    expect((await unlike(outsider, postId)).statusCode).toBe(404);
    expect((await comment(outsider, postId, 'hi')).statusCode).toBe(404);
    expect((await call(outsider, 'GET', `/api/v1/feed/${postId}/likes`)).statusCode).toBe(404);
  });

  it('deleting the post takes its likes and comments with it', async () => {
    const { postId } = await postedDay();
    await like(mate, postId);
    await comment(mate, postId, 'bye');
    const res = await call(owner, 'DELETE', `/api/v1/guilds/${guildId}/posts/${postId}`);
    expect(res.statusCode).toBe(204);
    expect(await prisma.postLike.count({ where: { postId } })).toBe(0);
    expect(await prisma.postComment.count({ where: { postId } })).toBe(0);
  });
});

describe('notifications for likes and comments', () => {
  interface Note {
    type: string;
    title: string;
    body: string;
    data: { postId?: string };
  }
  async function notes(who: Member, postId: string): Promise<Note[]> {
    const res = await call(who, 'GET', '/api/v1/notifications');
    return (res.json().notifications as Note[]).filter((n) => n.data.postId === postId);
  }

  it('tells the author about a like once, however often it is redone', async () => {
    const { postId: id } = await postedDay();
    await call(mate, 'POST', `/api/v1/feed/${id}/like`);
    await call(mate, 'DELETE', `/api/v1/feed/${id}/like`);
    await call(mate, 'POST', `/api/v1/feed/${id}/like`);
    expect(await notes(owner, id)).toMatchObject([
      { type: 'POST_LIKE', title: 'New like', body: 'mate liked your post' },
    ]);
  });

  it('tells the author about each comment and drops it with the comment', async () => {
    const { postId: id } = await postedDay();
    const url = `/api/v1/feed/${id}/comments`;
    const first = await call(mate, 'POST', url, { text: 'Strong work' });
    await call(mate, 'POST', url, { text: 'x'.repeat(300) });
    const told = await notes(owner, id);
    expect(told.map((n) => n.type)).toEqual(['POST_COMMENT', 'POST_COMMENT']);
    expect(told[1]).toMatchObject({ title: 'New comment', body: 'mate: Strong work' });
    expect(told[0].body.length).toBeLessThanOrEqual(120);

    await call(mate, 'DELETE', `${url}/${first.json().id}`);
    expect(await notes(owner, id)).toHaveLength(1);
  });

  it('says nothing about your own likes and comments', async () => {
    const { postId: id } = await postedDay();
    await call(owner, 'POST', `/api/v1/feed/${id}/like`);
    await call(owner, 'POST', `/api/v1/feed/${id}/comments`, { text: 'me again' });
    expect(await notes(owner, id)).toEqual([]);
  });
});

describe('the feed understands what a challenge was set up with', () => {
  const daily = (baseTarget: number) => ({
    winCondition: 'DAILY_QUOTA_STREAK',
    rulesConfig: { cadence: 'DAILY', progression: { type: 'FIXED', baseTarget } },
  });
  const posted = async (extra: Record<string, unknown>, value: number, logged: object = {}) => {
    const id = await createChallenge(extra);
    await log(owner, id, value, logged);
    const res = await finish(owner, id);
    expect(res.statusCode, res.body).toBe(201);
    const feed = (await call(owner, 'GET', '/api/v1/feed?limit=1')).json();
    return feed.posts[0];
  };

  it('sends the sport and the quota of that day', async () => {
    const post = await posted({ ...daily(5), sportCategory: 'SWIMMING' }, 2);
    expect(post.competition.sportCategory).toBe('SWIMMING');
    expect(post.goal).toEqual({ value: 5, period: 'DAY' });
  });

  it('a weekly quota and a whole-challenge target are named as such', async () => {
    const weekly = await posted(
      { rulesConfig: { cadence: 'WEEKLY', progression: { type: 'FIXED', baseTarget: 20 } } },
      2,
    );
    expect(weekly.goal).toEqual({ value: 20, period: 'WEEK' });
    const race = await posted({ winCondition: 'FIRST_TO_GOAL', targetValue: 50 }, 2);
    expect(race.goal).toEqual({ value: 50, period: 'CHALLENGE' });
    const open = await posted({}, 2);
    expect(open.goal).toBeNull();
  });

  it('a multi-metric challenge is totalled in points', async () => {
    const post = await posted(
      {
        winCondition: 'MULTI_METRIC_POINTS',
        metricType: 'CUSTOM_POINTS',
        // Calories: no other test here logs them, so only this session can score.
        rulesConfig: { metricWeights: [{ metricType: 'CALORIES_KCAL', pointsPerUnit: 10 }] },
      },
      3,
      { metricType: 'CALORIES_KCAL' },
    );
    expect(post.totals).toEqual([{ metricType: 'CUSTOM_POINTS', value: 30 }]);
    expect(post.sessionAmounts).toEqual([{ metricType: 'CUSTOM_POINTS', value: 30 }]);
  });
});

describe('repeat work is not paid for twice', () => {
  const settle = () => new Promise((done) => setTimeout(done, 200));
  const cost = async (run: () => Promise<{ statusCode: number }>) => {
    await settle();
    const before = queries;
    expect((await run()).statusCode).toBe(200);
    await settle();
    return queries - before;
  };

  it('listing more challenges with quotas costs no more queries', async () => {
    const list = () => call(owner, 'GET', '/api/v1/competitions');
    const add = () =>
      createChallenge({
        winCondition: 'DAILY_QUOTA_STREAK',
        rulesConfig: { cadence: 'DAILY', progression: { type: 'FIXED', baseTarget: 1 } },
      });
    await add();
    await list(); // the first read stores any progress that changed
    const few = await cost(list);
    for (let i = 0; i < 4; i++) await add();
    await list();
    // One spare for an expiring cached setting; a query per challenge would add four.
    expect(await cost(list)).toBeLessThanOrEqual(few + 1);
  });

  it('syncing already known records costs no more for many than for few', async () => {
    const records = Array.from({ length: 30 }, (_, i) => ({
      externalRecordId: `hc:known:${i}`,
      metricType: 'STEPS',
      value: 100,
      recordedAt: iso(-HOUR),
    }));
    const sync = (count: number) => () =>
      call(owner, 'POST', '/api/v1/activities/sync', { records: records.slice(0, count) });
    expect((await sync(30)()).statusCode).toBe(200);
    const few = await cost(sync(2));
    // One spare: a cached setting can expire between the two.
    expect(await cost(sync(30))).toBeLessThanOrEqual(few + 1);
  });

  it('syncing new records costs no more for many than for few', async () => {
    const sync = (prefix: string, count: number) => () =>
      call(owner, 'POST', '/api/v1/activities/sync', {
        records: Array.from({ length: count }, (_, i) => ({
          externalRecordId: `hc:${prefix}:${i}`,
          metricType: 'STEPS',
          value: 10,
          recordedAt: iso(-HOUR),
        })),
      });
    expect((await sync('warm', 1)()).statusCode).toBe(200);
    const few = await cost(sync('few', 2));
    // One spare for an expiring cached setting.
    expect(await cost(sync('many', 30))).toBeLessThanOrEqual(few + 1);
  });

  it('a record repeated within one sync is stored once', async () => {
    const record = {
      externalRecordId: 'hc:twice:1',
      metricType: 'STEPS',
      value: 50,
      recordedAt: iso(-HOUR),
    };
    const res = await call(owner, 'POST', '/api/v1/activities/sync', { records: [record, record] });
    expect(res.json()).toMatchObject({ inserted: 1, skippedDuplicates: 1 });
    expect(await prisma.activityLog.count({ where: { externalRecordId: 'hc:twice:1' } })).toBe(1);
  });

  it('a challenge page reads the activity log once', async () => {
    const id = await createChallenge({
      winCondition: 'DAILY_QUOTA_STREAK',
      rulesConfig: { cadence: 'DAILY', progression: { type: 'FIXED', baseTarget: 1 } },
    });
    await log(owner, id, 0.5);
    await settle();
    const before = logReads;
    const res = await call(owner, 'GET', `/api/v1/competitions/${id}`);
    await settle();
    expect(res.json().currentPeriod).toHaveProperty('myValue');
    expect(logReads - before).toBe(1);
  });

  it('uploaded images can be cached for good', async () => {
    await fs.writeFile(path.join(uploadDir, 'avatars', 'cache-check.png'), 'x');
    const res = await app.inject({ method: 'GET', url: '/uploads/avatars/cache-check.png' });
    expect(res.statusCode).toBe(200);
    expect(res.headers['cache-control']).toBe('public, max-age=31536000, immutable');
  });
});

describe('challenge timezone', () => {
  const rules = (timezone: string) => ({
    timezone,
    cadence: 'DAILY',
    progression: { type: 'FIXED', baseTarget: 1 },
  });
  // Only a challenge on a shared clock, as older ones are, has a zone to change.
  const shared = (id: string) =>
    prisma.competition.update({ where: { id }, data: { startDate: null, endDate: null } });
  const patch = (who: Member, id: string, timezone: unknown) =>
    call(who, 'PATCH', `/api/v1/competitions/${id}/timezone`, { timezone });

  it('recounts the days already logged', async () => {
    // A metric no other test logs, since unattached logs count in every challenge.
    const id = await createChallenge({
      metricType: 'VOLUME_KG', winCondition: 'DAILY_QUOTA_STREAK', rulesConfig: rules('UTC'),
    });
    await shared(id);
    // Two logs on one UTC day that fall on two days further west.
    const day = new Date(Date.now() - 24 * HOUR).toISOString().slice(0, 10);
    await log(owner, id, 1, { metricType: 'VOLUME_KG', recordedAt: `${day}T01:00:00.000Z` });
    await log(owner, id, 1, { metricType: 'VOLUME_KG', recordedAt: `${day}T12:00:00.000Z` });
    const cleared = async () => {
      const body = (await call(owner, 'GET', `/api/v1/competitions/${id}`)).json();
      return body.participants.find((p: { userId: string }) => p.userId === owner.id).completedPeriods;
    };
    expect(await cleared()).toBe(1);
    const res = await patch(owner, id, 'America/Bogota');
    expect(res.statusCode, res.body).toBe(200);
    const row = await prisma.competitionParticipant.findFirstOrThrow({ where: { competitionId: id, userId: owner.id } });
    expect(row.completedPeriods).toBe(2);
    expect(await cleared()).toBe(2);
  });

  it('keeps the start time of day of one that has not begun', async () => {
    const id = await createChallenge({
      winCondition: 'DAILY_QUOTA_STREAK',
      rulesConfig: rules('America/Bogota'),
      startTime: '2099-01-10T05:00:00.000Z',
      endTime: '2099-01-20T05:00:00.000Z',
    });
    await shared(id);
    expect((await patch(owner, id, 'Europe/Berlin')).statusCode).toBe(200);
    const row = await prisma.competition.findUniqueOrThrow({ where: { id } });
    expect(row.startTime.toISOString()).toBe('2099-01-09T23:00:00.000Z');
    expect(row.endTime.toISOString()).toBe('2099-01-19T23:00:00.000Z');
  });

  it('works on a challenge without rules, and refuses strangers, other players and nonsense', async () => {
    const id = await createChallenge();
    await shared(id);
    expect((await patch(mate, id, 'Europe/Berlin')).statusCode).toBe(403);
    expect((await patch(outsider, id, 'Europe/Berlin')).statusCode).toBe(403);
    for (const bad of ['Nowhere/Town', '', null, undefined, 5]) {
      expect((await patch(owner, id, bad)).statusCode).toBe(400);
    }
    expect((await patch(owner, id, 'Europe/Berlin')).statusCode).toBe(200);
    expect((await call(owner, 'GET', `/api/v1/competitions/${id}`)).json().rulesConfig.timezone).toBe('Europe/Berlin');
  });
});

describe('shared first place', () => {
  it('shows, pays and notifies tied players alike, whatever extra they did', async () => {
    const id = await createChallenge({
      metricType: 'DURATION_SECONDS',
      winCondition: 'DAILY_QUOTA_STREAK',
      rulesConfig: { timezone: 'UTC', cadence: 'DAILY', progression: { type: 'FIXED', baseTarget: 60 } },
      stakeType: 'MONEY', stakeAmount: 10, stakeCurrency: 'EUR',
    });
    expect((await call(mate, 'POST', `/api/v1/competitions/${id}/join`, { acceptStake: true })).statusCode).toBeLessThan(300);
    await log(owner, id, 600, { metricType: 'DURATION_SECONDS' });
    await log(mate, id, 9000, { metricType: 'DURATION_SECONDS' });

    const ranks = async () =>
      (await call(owner, 'GET', `/api/v1/competitions/${id}`)).json().participants.map((p: { rank: number }) => p.rank);
    expect(await ranks()).toEqual([1, 1]);
    for (const who of [owner, mate]) {
      const mine = (await call(who, 'GET', '/api/v1/competitions')).json().competitions.find((c: { id: string }) => c.id === id);
      expect(mine.myRank).toBe(1);
    }

    await settleCompetition(prisma, null, id);
    expect(await ranks()).toEqual([1, 1]);
    const detail = (await call(owner, 'GET', `/api/v1/competitions/${id}`)).json();
    expect(detail.settlement).toEqual([]);
    expect(new Set(detail.participants.map((p: { xpAwarded: number }) => p.xpAwarded)).size).toBe(1);
    const notes = await prisma.notification.findMany({ where: { type: { in: ['STAKE_WON', 'STAKE_LOST'] } } });
    expect(notes.map((n) => n.type)).toEqual(['STAKE_WON', 'STAKE_WON']);
    expect(notes[0]!.body).toContain('nobody owes anything');
  });
});
