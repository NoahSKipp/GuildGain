import type { Prisma, PrismaClient } from '@prisma/client';
import type { FastifyPluginAsync } from 'fastify';
import type { Redis } from 'ioredis';
import { z } from 'zod';
import { entryMetadata, manualActivitySchema, NO_VALUE, resolveValue } from '../lib/manual-entry.js';
import { personSelect } from '../services/daily-post-service.js';
import { addDays, dateIn, startOfDate } from '../services/day-service.js';
import {
  applyLogRequest,
  closeDueLogRequests,
  playerZone,
  votersFor,
} from '../services/log-request-service.js';
import { missingPhoto } from '../services/photo-policy.js';
import { createNotification } from '../services/stakes.js';
import { formatAmount } from '../lib/format-amount.js';

export interface LogRequestRoutesOptions {
  prisma: PrismaClient;
  redis: Redis | null;
}

/** How long a decided request stays listed. */
const HISTORY_MS = 7 * 86_400_000;

const createSchema = manualActivitySchema.extend({
  competitionId: z.string().uuid(),
  recordedAt: z.string().datetime(),
  note: z.string().trim().max(140).nullish(),
});
const idParam = z.object({ requestId: z.string().uuid() });
const listQuery = z.object({ guildId: z.string().uuid().optional() });
const voteSchema = z.object({ approve: z.boolean().nullable() });

const include = {
  user: { select: personSelect },
  votes: { include: { user: { select: personSelect } }, orderBy: { updatedAt: 'asc' } },
  competition: {
    select: { name: true, guildId: true, unitLabel: true, sportCategory: true, metricType: true },
  },
} satisfies Prisma.LogRequestInclude;

type Loaded = Prisma.LogRequestGetPayload<{ include: typeof include }>;

const conflict = (message: string) => ({ error: 'Conflict', message });

export const logRequestRoutes: FastifyPluginAsync<LogRequestRoutesOptions> = async (fastify, opts) => {
  fastify.addHook('preHandler', fastify.authenticate);
  const { prisma, redis } = opts;

  /** Requests as [viewerId] sees them, with the people and photos they name. */
  async function view(requests: Loaded[], viewerId: string) {
    const guildIds = [...new Set(requests.map((r) => r.competition.guildId!))];
    const members = await prisma.guildMember.findMany({
      where: { guildId: { in: guildIds } },
      select: { guildId: true, user: { select: personSelect } },
    });
    const photoIds = requests.flatMap((r) => {
      const id = (r.metadata as { progressPhotoId?: string } | null)?.progressPhotoId;
      return id ? [id] : [];
    });
    const photos = photoIds.length
      ? await prisma.progressPhoto.findMany({
          where: { id: { in: photoIds } },
          select: { id: true, imageUrl: true },
        })
      : [];

    return requests.map((r) => {
      const guildId = r.competition.guildId!;
      const pending = r.status === 'PENDING';
      const voters = members
        .filter((m) => m.guildId === guildId && r.voterIds.includes(m.user.id))
        .map((m) => m.user);
      const mine = r.votes.find((v) => v.userId === viewerId);
      const photoId = (r.metadata as { progressPhotoId?: string } | null)?.progressPhotoId;
      const votersWho = (approve: boolean) =>
        r.votes.filter((v) => v.approve === approve).map((v) => ({ ...v.user, votedAt: v.updatedAt.toISOString() }));
      return {
        id: r.id,
        guildId,
        competitionId: r.competitionId,
        competitionName: r.competition.name,
        sportCategory: r.competition.sportCategory,
        metricType: r.metricType,
        unitLabel: r.metricType === r.competition.metricType ? r.competition.unitLabel : null,
        value: r.value,
        note: r.note,
        imageUrl: photos.find((p) => p.id === photoId)?.imageUrl ?? null,
        localDate: r.localDate,
        status: r.status,
        createdAt: r.createdAt.toISOString(),
        closesAt: r.closesAt.toISOString(),
        requester: r.user,
        mine: r.userId === viewerId,
        canVote: pending && r.closesAt > new Date() && voters.some((v) => v.id === viewerId),
        myVote: mine?.approve ?? null,
        approvals: votersWho(true),
        denials: votersWho(false),
        waiting: voters.filter((p) => !r.votes.some((v) => v.userId === p.id)),
      };
    });
  }

  /** The request, if the viewer is in the guild it was sent to. */
  const findVisible = (id: string, userId: string) =>
    prisma.logRequest.findFirst({
      where: { id, competition: { guild: { members: { some: { userId } } } } },
      include,
    });

  fastify.get('/api/v1/log-requests', async (request, reply) => {
    const query = listQuery.safeParse(request.query);
    if (!query.success) return reply.code(400).send({ error: 'Invalid query' });
    const userId = request.user.id;
    // Servers without Redis run no sweep, so what is due is decided on the way.
    await closeDueLogRequests(prisma, redis);
    const requests = await prisma.logRequest.findMany({
      where: {
        competition: {
          ...(query.data.guildId ? { guildId: query.data.guildId } : {}),
          guild: { members: { some: { userId } } },
        },
        OR: [
          { status: 'PENDING' },
          {
            status: { in: ['APPROVED', 'REJECTED'] },
            closesAt: { gt: new Date(Date.now() - HISTORY_MS) },
          },
        ],
      },
      include,
      orderBy: { createdAt: 'desc' },
      take: 100,
    });
    return { requests: await view(requests, userId) };
  });

  fastify.post('/api/v1/log-requests', async (request, reply) => {
    const parsed = createSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'Validation Error', details: parsed.error.flatten() });
    }
    const data = parsed.data;
    const userId = request.user.id;
    const value = resolveValue(data);
    if (value <= 0) return reply.code(400).send(NO_VALUE);

    const competition = await prisma.competition.findUnique({
      where: { id: data.competitionId },
      include: { participants: { where: { userId }, select: { userId: true } } },
    });
    const guildId = competition?.guildId;
    const inGuild =
      !!guildId && (await prisma.guildMember.count({ where: { guildId, userId } })) > 0;
    if (!competition || !guildId || !inGuild || competition.participants.length === 0) {
      return reply.code(404).send({ error: 'Not Found' });
    }
    if (competition.status !== 'ACTIVE') {
      return reply.code(409).send(conflict('This challenge has finished.'));
    }

    const now = new Date();
    const zone = playerZone(request.user.timezone, competition);
    const today = dateIn(now, zone);
    const recordedAt = new Date(data.recordedAt);
    const localDate = dateIn(recordedAt, zone);
    if (localDate !== addDays(today, -1)) {
      return reply.code(400).send({ error: 'Bad Request', message: 'Only yesterday can be added.' });
    }
    if (localDate < (competition.startDate ?? dateIn(competition.startTime, zone))) {
      return reply.code(409).send(conflict('This challenge had not started yesterday.'));
    }
    const noPhoto = await missingPhoto(prisma, competition.id, userId, data.progressPhotoId);
    if (noPhoto) {
      return reply.code(422).send({ error: 'Photo Required', code: 'PHOTO_REQUIRED', message: noPhoto });
    }
    const waiting = await prisma.logRequest.count({
      where: { userId, competitionId: competition.id, localDate, status: 'PENDING' },
    });
    if (waiting > 0) {
      return reply.code(409).send(conflict('You already have an entry waiting for that day.'));
    }

    const voterIds = await votersFor(prisma, guildId, userId);
    const created = await prisma.$transaction(async (tx) => {
      const row = await tx.logRequest.create({
        data: {
          userId,
          competitionId: competition.id,
          metricType: data.metricType,
          value,
          metadata: entryMetadata(data),
          recordedAt,
          localDate,
          note: data.note || null,
          voterIds,
          // With nobody to ask there is nothing to wait for.
          status: voterIds.length === 0 ? 'APPROVED' : 'PENDING',
          closesAt: startOfDate(addDays(today, 1), zone),
        },
        include,
      });
      const { username, avatarUrl } = row.user;
      for (const voterId of voterIds) {
        await createNotification(tx, {
          userId: voterId,
          type: 'LOG_APPROVAL',
          title: `${username} needs your vote`,
          body: `${competition.name}: ${formatAmount(value, data.metricType, row.competition.unitLabel)} for yesterday`,
          data: { requestId: row.id, guildId, avatarUrl },
        });
      }
      return row;
    });
    if (created.status === 'APPROVED') await applyLogRequest(prisma, redis, created);
    return reply.code(201).send((await view([created], userId))[0]);
  });

  fastify.put('/api/v1/log-requests/:requestId/vote', async (request, reply) => {
    const params = idParam.safeParse(request.params);
    const body = voteSchema.safeParse(request.body);
    if (!params.success || !body.success) return reply.code(400).send({ error: 'Invalid request' });
    const userId = request.user.id;
    const found = await findVisible(params.data.requestId, userId);
    if (!found) return reply.code(404).send({ error: 'Not Found' });
    if (!found.voterIds.includes(userId)) {
      return reply.code(403).send({ error: 'Forbidden', message: 'You were not asked about this one.' });
    }
    if (found.status !== 'PENDING' || found.closesAt <= new Date()) {
      return reply.code(409).send(conflict('Voting has closed.'));
    }

    const key = { requestId: found.id, userId };
    const { approve } = body.data;
    if (approve === null) {
      await prisma.logVote.deleteMany({ where: key });
    } else {
      await prisma.logVote.upsert({
        where: { requestId_userId: key },
        create: { ...key, approve },
        update: { approve },
      });
    }
    const updated = await findVisible(found.id, userId);
    return (await view([updated!], userId))[0];
  });

  fastify.delete('/api/v1/log-requests/:requestId', async (request, reply) => {
    const params = idParam.safeParse(request.params);
    if (!params.success) return reply.code(400).send({ error: 'Invalid request' });
    const { count } = await prisma.logRequest.updateMany({
      where: { id: params.data.requestId, userId: request.user.id, status: 'PENDING' },
      data: { status: 'WITHDRAWN' },
    });
    if (count === 0) return reply.code(404).send({ error: 'Not Found' });
    // Nobody is left with a vote to cast.
    await prisma.notification.deleteMany({
      where: { type: 'LOG_APPROVAL', data: { path: ['requestId'], equals: params.data.requestId } },
    });
    return reply.code(204).send();
  });
};
