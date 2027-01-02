import { PrismaClient } from '@prisma/client';
import type { FastifyInstance } from 'fastify';
import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import { buildApp } from '../src/app.js';
import { loadEnv } from '../src/config/env.js';
import { settleCompetition } from '../src/services/competition-service.js';
import { closeDueLogRequests } from '../src/services/log-request-service.js';
import { invalidateServerSettingsCache } from '../src/services/server-settings-service.js';

// These tests delete all data: point DATABASE_URL at a throwaway database.
const DATABASE_URL =
  process.env.DATABASE_URL ?? 'postgresql://guildgain:guildgain@127.0.0.1:5432/guildgain?schema=public';
const REDIS_URL = process.env.REDIS_URL ?? 'redis://127.0.0.1:6379';

const DAY = 86_400_000;
interface Member { token: string; id: string }
let prisma: PrismaClient;
let app: FastifyInstance;
let count = 0;

async function register(): Promise<Member> {
  const username = `member${++count}`;
  const res = await app.inject({
    method: 'POST', url: '/api/v1/auth/local/register',
    payload: { username, displayName: username, password: 'test-password-1' },
  });
  expect(res.statusCode, res.body).toBe(201);
  return { token: res.json().accessToken, id: res.json().user.id };
}
const call = (who: Member, method: 'GET' | 'POST' | 'PUT' | 'DELETE', url: string, payload?: object) =>
  app.inject({ method, url: `/api/v1${url}`, payload, headers: { authorization: `Bearer ${who.token}` } });

/** A guild of [size] members, all in one push-up challenge that began three days ago. */
async function setup(size = 3) {
  const members: Member[] = [];
  for (let i = 0; i < size; i++) members.push(await register());
  const [sender] = members as [Member, ...Member[]];
  const guild = await prisma.guild.create({
    data: {
      name: `Guild ${count}`,
      inviteCode: `code-${count}`,
      ownerId: sender.id,
      members: { create: members.map((m) => ({ userId: m.id })) },
    },
  });
  const challenge = await prisma.competition.create({
    data: {
      guildId: guild.id,
      creatorId: sender.id,
      name: 'Pushups',
      sportCategory: 'STRENGTH',
      metricType: 'REPS',
      winCondition: 'MOST_IN_TIMEFRAME',
      status: 'ACTIVE',
      startTime: new Date(Date.now() - 3 * DAY),
      endTime: new Date(Date.now() + 3 * DAY),
      participants: { create: members.map((m) => ({ userId: m.id })) },
    },
  });
  return { members, sender, voters: members.slice(1), guild, id: challenge.id };
}

const yesterday = () => new Date(Date.now() - DAY).toISOString();
const entry = (competitionId: string, value = 50) => ({
  competitionId, metricType: 'REPS', value, recordedAt: yesterday(),
});
async function send(who: Member, competitionId: string, value = 50): Promise<string> {
  const res = await call(who, 'POST', '/log-requests', { ...entry(competitionId, value), note: 'before bed' });
  expect(res.statusCode, res.body).toBe(201);
  return res.json().id;
}
const vote = (who: Member, id: string, approve: boolean | null) =>
  call(who, 'PUT', `/log-requests/${id}/vote`, { approve });
const total = async (who: Member, competitionId: string) =>
  (await prisma.competitionParticipant.findFirstOrThrow({ where: { competitionId, userId: who.id } })).currentValue;
const request = (id: string) => prisma.logRequest.findUniqueOrThrow({ where: { id } });
const close = () => closeDueLogRequests(prisma, null, new Date(Date.now() + 2 * DAY));
const notices = (who: Member, type: string) => prisma.notification.count({ where: { userId: who.id, type } });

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
  const boot = await app.inject({
    method: 'POST', url: '/api/v1/setup/bootstrap',
    payload: { adminUsername: 'owner', adminDisplayName: 'Owner', adminPassword: 'test-password-1' },
  });
  expect(boot.statusCode, boot.body).toBeLessThan(300);
});

afterAll(async () => {
  await app.close();
  await prisma.$disconnect();
});

describe('adding to yesterday', () => {
  it('asks every other member and counts nothing yet', async () => {
    const { sender, voters, id } = await setup();
    await send(sender, id);

    expect(await total(sender, id)).toBe(0);
    for (const v of voters) expect(await notices(v, 'LOG_APPROVAL')).toBe(1);
    expect(await notices(sender, 'LOG_APPROVAL')).toBe(0);
    const listed = (await call(voters[0]!, 'GET', '/log-requests')).json().requests;
    expect(listed).toHaveLength(1);
    expect(listed[0]).toMatchObject({ canVote: true, mine: false, myVote: null, value: 50, note: 'before bed' });
    expect(listed[0].waiting).toHaveLength(2);
  });

  it('counts at closing time once everyone approved, not before', async () => {
    const { sender, voters, id } = await setup();
    const req = await send(sender, id);
    for (const v of voters) expect((await vote(v, req, true)).statusCode).toBe(200);

    expect(await closeDueLogRequests(prisma, null, new Date())).toBe(0);
    expect(await total(sender, id)).toBe(0);
    await close();
    await close();

    expect((await request(req)).status).toBe('APPROVED');
    expect(await total(sender, id)).toBe(50);
    expect(await prisma.activityLog.count({ where: { userId: sender.id } })).toBe(1);
    expect(await notices(sender, 'LOG_RESULT')).toBe(1);
  });

  it('is rejected by one denial or one missing vote', async () => {
    const denied = await setup();
    const first = await send(denied.sender, denied.id);
    await vote(denied.voters[0]!, first, true);
    await vote(denied.voters[1]!, first, false);
    const silent = await setup();
    const second = await send(silent.sender, silent.id);
    await vote(silent.voters[0]!, second, true);
    await close();

    expect((await request(first)).status).toBe('REJECTED');
    expect((await request(second)).status).toBe('REJECTED');
    expect(await total(denied.sender, denied.id)).toBe(0);
  });

  it('lets a voter move or take back their vote until closing', async () => {
    const { sender, voters, id } = await setup(2);
    const [voter] = voters as [Member];
    const req = await send(sender, id);
    await vote(voter, req, false);
    expect((await vote(voter, req, null)).json().myVote).toBeNull();
    expect((await vote(voter, req, true)).json().myVote).toBe(true);
    await close();

    expect((await request(req)).status).toBe('APPROVED');
    expect((await vote(voter, req, false)).statusCode).toBe(409);
  });

  it('only lets other members vote', async () => {
    const { sender, id } = await setup();
    const req = await send(sender, id);

    expect((await vote(sender, req, true)).statusCode).toBe(403);
    expect((await vote(await register(), req, true)).statusCode).toBe(404);
  });

  it('does not wait for someone who left the guild', async () => {
    const { sender, voters, guild, id } = await setup();
    const req = await send(sender, id);
    await vote(voters[0]!, req, true);
    await prisma.guildMember.deleteMany({ where: { guildId: guild.id, userId: voters[1]!.id } });
    await close();

    expect((await request(req)).status).toBe('APPROVED');
  });

  it('counts at once when there is nobody to ask', async () => {
    const { sender, id } = await setup(1);
    const req = await send(sender, id);

    expect((await request(req)).status).toBe('APPROVED');
    expect(await total(sender, id)).toBe(50);
  });

  it('allows one waiting request per day, and another after withdrawing', async () => {
    const { sender, voters, id } = await setup();
    const req = await send(sender, id);
    expect((await call(sender, 'POST', '/log-requests', entry(id))).statusCode).toBe(409);

    expect((await call(voters[0]!, 'DELETE', `/log-requests/${req}`)).statusCode).toBe(404);
    expect((await call(sender, 'DELETE', `/log-requests/${req}`)).statusCode).toBe(204);
    expect(await notices(voters[0]!, 'LOG_APPROVAL')).toBe(0);
    await send(sender, id);
  });

  it('refuses today, older days and finished challenges', async () => {
    const { sender, id } = await setup();
    const at = (recordedAt: string) => call(sender, 'POST', '/log-requests', { ...entry(id), recordedAt });

    expect((await at(new Date().toISOString())).statusCode).toBe(400);
    expect((await at(new Date(Date.now() - 2 * DAY).toISOString())).statusCode).toBe(400);
    await prisma.competition.update({ where: { id }, data: { status: 'COMPLETED' } });
    expect((await at(yesterday())).statusCode).toBe(409);
  });

  it('cannot be skipped by logging straight away', async () => {
    const { sender, id } = await setup();
    for (const body of [entry(id), { ...entry(id), competitionId: null }]) {
      const res = await call(sender, 'POST', '/activities/manual', body);
      expect(res.statusCode, res.body).toBe(409);
      expect(res.json().code).toBe('APPROVAL_REQUIRED');
    }
    expect(await total(sender, id)).toBe(0);

    const today = await call(sender, 'POST', '/activities/manual', { competitionId: id, metricType: 'REPS', value: 5 });
    expect(today.statusCode, today.body).toBe(201);
  });

  it('holds the payout until the vote is over', async () => {
    const { sender, voters, id } = await setup();
    const req = await send(sender, id);
    expect((await settleCompetition(prisma, null, id)).settled).toBe(false);

    for (const v of voters) await vote(v, req, true);
    await close();
    expect((await settleCompetition(prisma, null, id)).settled).toBe(true);
    expect((await prisma.competition.findUniqueOrThrow({ where: { id } })).winnerUserId).toBe(sender.id);
  });

  it('can still be posted once approved, though its day has gone by', async () => {
    const { sender, voters, id } = await setup(2);
    const req = await send(sender, id);
    await vote(voters[0]!, req, true);
    await close();
    // Two days on from the entry's day, just after the vote closed.
    const day = new Date(Date.now() - 2 * DAY);
    const date = day.toISOString().slice(0, 10);
    const window = { localDate: date, dayStart: `${date}T00:00:00.000Z`, dayEnd: `${date}T23:59:59.999Z` };
    const post = () => call(sender, 'POST', `/competitions/${id}/finish-day`, window);
    await prisma.logRequest.update({
      where: { id: req },
      data: { localDate: date, closesAt: new Date(Date.now() - 2 * DAY) },
    });
    await prisma.activityLog.updateMany({ where: { userId: sender.id }, data: { localDate: date, recordedAt: day } });

    expect((await post()).statusCode).toBe(400);
    await prisma.logRequest.update({ where: { id: req }, data: { closesAt: new Date() } });
    const posted = await post();
    expect(posted.statusCode, posted.body).toBeLessThan(300);
  });

  it('keeps a streak that the late day completes', async () => {
    const { sender, voters, id } = await setup(2);
    await prisma.activityLog.create({
      data: {
        userId: sender.id, source: 'MANUAL', externalRecordId: 'seed', metricType: 'REPS', value: 1,
        recordedAt: new Date(Date.now() - 2 * DAY),
      },
    });
    const req = await send(sender, id);
    await call(sender, 'POST', '/activities/manual', { competitionId: id, metricType: 'REPS', value: 5 });
    await vote(voters[0]!, req, true);
    await close();

    const user = await prisma.user.findUniqueOrThrow({ where: { id: sender.id } });
    expect(user.currentStreak).toBe(3);
  });
});
