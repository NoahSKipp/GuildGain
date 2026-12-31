import { Prisma, type PrismaClient } from '@prisma/client';
import type { FastifyPluginAsync } from 'fastify';
import { z } from 'zod';
import { blankOrNullToNull } from '../lib/zod-helpers.js';
import { getDaySessions, sumByMetric, toFeedPost } from '../services/daily-post-service.js';

export interface DailyPostRoutesOptions {
  prisma: PrismaClient;
}

const HOUR = 3_600_000;
const compParam = z.object({ competitionId: z.string().uuid() });

const windowShape = {
  localDate: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
  dayStart: z.string().datetime(),
  dayEnd: z.string().datetime(),
};

/** A local day lasts 23 to 25 hours, and its date must agree with its bounds. */
function isLocalDay(w: { localDate: string; dayStart: string; dayEnd: string }): boolean {
  const start = Date.parse(w.dayStart);
  const hours = (Date.parse(w.dayEnd) - start) / HOUR;
  if (hours < 23 || hours > 25) return false;
  // Local noon is on the local date in UTC, or the day before for zones beyond UTC+12.
  const noon = start + 12 * HOUR;
  return [noon, noon + 24 * HOUR].some((t) => new Date(t).toISOString().slice(0, 10) === w.localDate);
}

const windowQuery = z.object(windowShape).refine(isLocalDay, 'Not a local day');

const finishBody = z
  .object({
    ...windowShape,
    text: blankOrNullToNull(z.string().trim().max(1000)),
    imageUrl: blankOrNullToNull(
      z
        .string()
        .max(300)
        .refine((v) => v.startsWith('/uploads/photos/') && !v.includes('..'), 'Invalid photo URL'),
    ),
  })
  .refine(isLocalDay, 'Not a local day');

export const dailyPostRoutes: FastifyPluginAsync<DailyPostRoutesOptions> = async (fastify, opts) => {
  fastify.addHook('preHandler', fastify.authenticate);
  const { prisma } = opts;

  /** The challenge, if the user takes part in it, and whether they belong to its guild. */
  async function findChallenge(competitionId: string, userId: string) {
    const competition = await prisma.competition.findUnique({
      where: { id: competitionId },
      include: { participants: { where: { userId }, select: { userId: true } } },
    });
    if (!competition) return null;
    const membership = competition.guildId
      ? await prisma.guildMember.findFirst({ where: { guildId: competition.guildId, userId } })
      : null;
    return { competition, isParticipant: competition.participants.length > 0, inGuild: !!membership };
  }

  function findDailyPost(authorId: string, competitionId: string, localDate: string) {
    return prisma.guildPost.findFirst({ where: { authorId, competitionId, localDate } });
  }

  fastify.get('/api/v1/competitions/:competitionId/day', async (request, reply) => {
    const params = compParam.safeParse(request.params);
    const query = windowQuery.safeParse(request.query);
    if (!params.success || !query.success) return reply.code(400).send({ error: 'Invalid request' });

    const found = await findChallenge(params.data.competitionId, request.user.id);
    if (!found) return reply.code(404).send({ error: 'Not Found' });
    if (!found.isParticipant) return reply.code(403).send({ error: 'Forbidden' });

    const { localDate, dayStart, dayEnd } = query.data;
    const [sessions, post] = await Promise.all([
      getDaySessions(
        prisma,
        request.user.id,
        found.competition,
        new Date(dayStart),
        new Date(dayEnd),
      ),
      findDailyPost(request.user.id, found.competition.id, localDate),
    ]);
    return {
      localDate,
      sessionCount: sessions.length,
      totals: sumByMetric(sessions),
      finished: !!post,
      canFinish:
        !post && sessions.length > 0 && found.inGuild && found.competition.status !== 'CANCELLED',
    };
  });

  fastify.post('/api/v1/competitions/:competitionId/finish-day', async (request, reply) => {
    const params = compParam.safeParse(request.params);
    const body = finishBody.safeParse(request.body);
    if (!params.success || !body.success) return reply.code(400).send({ error: 'Invalid request' });

    const userId = request.user.id;
    const found = await findChallenge(params.data.competitionId, userId);
    if (!found) return reply.code(404).send({ error: 'Not Found' });
    const { competition } = found;
    if (!competition.guildId) {
      return reply.code(400).send({ error: 'Bad Request', message: 'Only guild challenges have a feed.' });
    }
    if (!found.isParticipant || !found.inGuild) return reply.code(403).send({ error: 'Forbidden' });

    const { localDate, dayStart, dayEnd, text, imageUrl } = body.data;
    const existing = await findDailyPost(userId, competition.id, localDate);
    if (existing) return toFeedPost(prisma, existing, competition);

    if (competition.status === 'CANCELLED') {
      return reply.code(409).send({ error: 'Conflict', message: 'This challenge was cancelled.' });
    }
    const start = new Date(dayStart);
    const end = new Date(dayEnd);
    const now = Date.now();
    // An hour of grace for a popup opened just before midnight.
    if (now < start.getTime() || now >= end.getTime() + HOUR) {
      return reply.code(400).send({ error: 'Bad Request', message: 'That day can no longer be finished.' });
    }
    const sessions = await getDaySessions(prisma, userId, competition, start, end);
    if (sessions.length === 0) {
      return reply.code(409).send({ error: 'Conflict', message: 'Log a session before finishing.' });
    }

    try {
      const post = await prisma.guildPost.create({
        data: {
          guildId: competition.guildId,
          authorId: userId,
          competitionId: competition.id,
          text: text ?? null,
          imageUrl: imageUrl ?? null,
          localDate,
          dayStart: start,
          dayEnd: end,
        },
      });
      return reply.code(201).send(await toFeedPost(prisma, post, competition));
    } catch (error) {
      // Two taps at once: the unique index keeps one, and both callers get it.
      if (error instanceof Prisma.PrismaClientKnownRequestError && error.code === 'P2002') {
        const post = await findDailyPost(userId, competition.id, localDate);
        if (post) return toFeedPost(prisma, post, competition);
      }
      throw error;
    }
  });
};
