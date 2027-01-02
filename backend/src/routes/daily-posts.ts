import { Prisma, type PrismaClient } from '@prisma/client';
import type { FastifyPluginAsync } from 'fastify';
import { z } from 'zod';
import { blankOrNullToNull } from '../lib/zod-helpers.js';
import {
  getDaySessions,
  likeSummary,
  loadDailyPost,
  loadDailyPosts,
  personSelect,
  sumByMetric,
} from '../services/daily-post-service.js';
import { createNotification } from '../services/stakes.js';
import { normalizeUserPreferences } from '../services/user-preferences.js';

export interface DailyPostRoutesOptions {
  prisma: PrismaClient;
}

const HOUR = 3_600_000;
const FINISH_GRACE_MS = 25 * HOUR;
const NOTE_BODY_MAX = 120;
const shorten = (text: string) =>
  text.length > NOTE_BODY_MAX ? `${text.slice(0, NOTE_BODY_MAX - 1)}…` : text;
const NOTHING_LOGGED = { error: 'Conflict', message: 'Log a session before finishing.' };
const compParam = z.object({ competitionId: z.string().uuid() });
const postParam = z.object({ postId: z.string().uuid() });
const feedQuery = z.object({
  limit: z.coerce.number().int().min(1).max(100).default(30),
  // Where the previous page ended: "<createdAt>_<postId>".
  before: z
    .string()
    .transform((v) => v.split('_'))
    .pipe(z.tuple([z.string().datetime(), z.string().uuid()]))
    .optional(),
});

const commentParam = z.object({ postId: z.string().uuid(), commentId: z.string().uuid() });
const commentBody = z.object({ text: z.string().trim().min(1).max(500) });

export const windowShape = {
  localDate: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
  dayStart: z.string().datetime(),
  dayEnd: z.string().datetime(),
};

/** A local day lasts 23 to 25 hours, and its date must agree with its bounds. */
export function isLocalDay(w: { localDate: string; dayStart: string; dayEnd: string }): boolean {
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

  /** Daily posts the user may see: from their guilds, and visible or their own. */
  function readableBy(userId: string) {
    return {
      localDate: { not: null },
      guild: { members: { some: { userId } } },
      OR: [{ isVisible: true }, { authorId: userId }],
    } satisfies Prisma.GuildPostWhereInput;
  }

  function findReadable(postId: string, userId: string) {
    return prisma.guildPost.findFirst({ where: { id: postId, ...readableBy(userId) } });
  }

  function toComment(
    comment: {
      id: string;
      authorId: string;
      text: string;
      createdAt: Date;
      author: { id: string; displayName: string; username: string; avatarUrl: string | null };
    },
    postAuthorId: string,
    viewerId: string,
  ) {
    return {
      id: comment.id,
      author: comment.author,
      text: comment.text,
      createdAt: comment.createdAt.toISOString(),
      canDelete: comment.authorId === viewerId || postAuthorId === viewerId,
    };
  }

  /** One notification per person per post, so unliking and liking again stays quiet. */
  async function tellAboutLike(post: { id: string; authorId: string }, actorId: string) {
    const told = await prisma.notification.findFirst({
      where: {
        userId: post.authorId,
        type: 'POST_LIKE',
        AND: [
          { data: { path: ['postId'], equals: post.id } },
          { data: { path: ['actorId'], equals: actorId } },
        ],
      },
      select: { id: true },
    });
    if (told) return;
    const actor = await prisma.user.findUniqueOrThrow({
      where: { id: actorId },
      select: { username: true },
    });
    await createNotification(prisma, {
      userId: post.authorId,
      type: 'POST_LIKE',
      title: 'New like',
      body: `${actor.username} liked your post`,
      data: { postId: post.id, actorId },
    });
  }

  fastify.get('/api/v1/feed', async (request, reply) => {
    const query = feedQuery.safeParse(request.query);
    if (!query.success) return reply.code(400).send({ error: 'Invalid request' });
    const userId = request.user.id;

    const viewer = await prisma.user.findUniqueOrThrow({
      where: { id: userId },
      select: { preferences: true },
    });
    if (!normalizeUserPreferences(viewer.preferences).showGuildBoard) {
      return { hidden: true, posts: [], nextCursor: null };
    }

    const { limit, before } = query.data;
    const older: Prisma.GuildPostWhereInput = before
      ? {
          OR: [
            { createdAt: { lt: new Date(before[0]) } },
            { createdAt: new Date(before[0]), id: { lt: before[1] } },
          ],
        }
      : {};
    // One extra row tells us whether another page exists.
    const rows = await prisma.guildPost.findMany({
      where: { AND: [readableBy(userId), older] },
      orderBy: [{ createdAt: 'desc' }, { id: 'desc' }],
      take: limit + 1,
    });
    const page = rows.slice(0, limit);
    const last = page.at(-1);
    const loaded = await loadDailyPosts(prisma, page, userId);
    return {
      hidden: false,
      posts: loaded.flatMap((daily) => (daily ? [daily.view] : [])),
      nextCursor: rows.length > limit && last ? `${last.createdAt.toISOString()}_${last.id}` : null,
    };
  });

  fastify.get('/api/v1/feed/:postId', async (request, reply) => {
    const params = postParam.safeParse(request.params);
    if (!params.success) return reply.code(400).send({ error: 'Invalid request' });

    const userId = request.user.id;
    const post = await findReadable(params.data.postId, userId);
    const daily = post ? await loadDailyPost(prisma, post, userId) : null;
    if (!post || !daily) return reply.code(404).send({ error: 'Not Found' });
    const comments = await prisma.postComment.findMany({
      where: { postId: post.id },
      orderBy: [{ createdAt: 'asc' }, { id: 'asc' }],
      include: { author: { select: personSelect } },
    });
    return {
      post: daily.view,
      sessions: daily.sessions,
      comments: comments.map((comment) => toComment(comment, post.authorId, userId)),
    };
  });

  fastify.post('/api/v1/feed/:postId/like', async (request, reply) => {
    const params = postParam.safeParse(request.params);
    if (!params.success) return reply.code(400).send({ error: 'Invalid request' });
    const userId = request.user.id;
    const post = await findReadable(params.data.postId, userId);
    if (!post) return reply.code(404).send({ error: 'Not Found' });

    // Liking twice is the same as liking once, also when both taps arrive together.
    const { count } = await prisma.postLike.createMany({
      data: [{ postId: post.id, userId }],
      skipDuplicates: true,
    });
    if (count > 0 && post.authorId !== userId) await tellAboutLike(post, userId);
    return likeSummary(prisma, post.id, userId);
  });

  fastify.delete('/api/v1/feed/:postId/like', async (request, reply) => {
    const params = postParam.safeParse(request.params);
    if (!params.success) return reply.code(400).send({ error: 'Invalid request' });
    const userId = request.user.id;
    const post = await findReadable(params.data.postId, userId);
    if (!post) return reply.code(404).send({ error: 'Not Found' });

    await prisma.postLike.deleteMany({ where: { postId: post.id, userId } });
    return likeSummary(prisma, post.id, userId);
  });

  fastify.get('/api/v1/feed/:postId/likes', async (request, reply) => {
    const params = postParam.safeParse(request.params);
    if (!params.success) return reply.code(400).send({ error: 'Invalid request' });
    const post = await findReadable(params.data.postId, request.user.id);
    if (!post) return reply.code(404).send({ error: 'Not Found' });

    const likes = await prisma.postLike.findMany({
      where: { postId: post.id },
      orderBy: { createdAt: 'desc' },
      include: { user: { select: personSelect } },
    });
    return { users: likes.map((like) => like.user) };
  });

  fastify.post('/api/v1/feed/:postId/comments', async (request, reply) => {
    const params = postParam.safeParse(request.params);
    const body = commentBody.safeParse(request.body);
    if (!params.success || !body.success) return reply.code(400).send({ error: 'Invalid request' });
    const userId = request.user.id;
    const post = await findReadable(params.data.postId, userId);
    if (!post) return reply.code(404).send({ error: 'Not Found' });

    const comment = await prisma.postComment.create({
      data: { postId: post.id, authorId: userId, text: body.data.text },
      include: { author: { select: personSelect } },
    });
    if (post.authorId !== userId) {
      await createNotification(prisma, {
        userId: post.authorId,
        type: 'POST_COMMENT',
        title: 'New comment',
        body: shorten(`${comment.author.username}: ${comment.text}`),
        data: { postId: post.id, commentId: comment.id },
      });
    }
    return reply.code(201).send(toComment(comment, post.authorId, userId));
  });

  fastify.delete('/api/v1/feed/:postId/comments/:commentId', async (request, reply) => {
    const params = commentParam.safeParse(request.params);
    if (!params.success) return reply.code(400).send({ error: 'Invalid request' });
    const userId = request.user.id;
    const post = await findReadable(params.data.postId, userId);
    const comment = post
      ? await prisma.postComment.findFirst({
          where: { id: params.data.commentId, postId: post.id },
        })
      : null;
    if (!post || !comment) return reply.code(404).send({ error: 'Not Found' });
    if (comment.authorId !== userId && post.authorId !== userId) {
      return reply.code(403).send({ error: 'Forbidden' });
    }
    await prisma.postComment.deleteMany({ where: { id: comment.id } });
    // A removed comment must not live on in the author's notifications.
    await prisma.notification.deleteMany({
      where: {
        userId: post.authorId,
        type: 'POST_COMMENT',
        data: { path: ['commentId'], equals: comment.id },
      },
    });
    return reply.code(204).send();
  });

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
        localDate,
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
    if (existing) return (await loadDailyPost(prisma, existing, userId))?.view ?? reply.code(409).send(NOTHING_LOGGED);

    if (competition.status === 'CANCELLED') {
      return reply.code(409).send({ error: 'Conflict', message: 'This challenge was cancelled.' });
    }
    const start = new Date(dayStart);
    const end = new Date(dayEnd);
    const now = Date.now();
    // A day stays open through the whole next one (25 hours when the clocks change).
    // A late entry only counts once its vote closes, so its day stays postable for a day after that.
    const lateEntry = () =>
      prisma.logRequest.findFirst({
        where: {
          userId,
          competitionId: competition.id,
          localDate,
          status: 'APPROVED',
          closesAt: { gt: new Date(now - FINISH_GRACE_MS) },
        },
        select: { id: true },
      });
    if (now < start.getTime() || (now >= end.getTime() + FINISH_GRACE_MS && !(await lateEntry()))) {
      return reply.code(400).send({ error: 'Bad Request', message: 'That day can no longer be finished.' });
    }
    const sessions = await getDaySessions(prisma, userId, competition, localDate, start, end);
    if (sessions.length === 0) {
      return reply.code(409).send(NOTHING_LOGGED);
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
      return reply.code(201).send((await loadDailyPost(prisma, post, userId))!.view);
    } catch (error) {
      // Two taps at once: the unique index keeps one, and both callers get it.
      if (error instanceof Prisma.PrismaClientKnownRequestError && error.code === 'P2002') {
        const post = await findDailyPost(userId, competition.id, localDate);
        const daily = post && (await loadDailyPost(prisma, post, userId));
        if (daily) return daily.view;
      }
      throw error;
    }
  });
};
