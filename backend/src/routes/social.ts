import type { PrismaClient } from '@prisma/client';
import type { FastifyPluginAsync } from 'fastify';
import { z } from 'zod';
import type { AppEnv } from '../config/env.js';
import { blankOrNullToNull, nullToUndefined } from '../lib/zod-helpers.js';
import { loadDailyPosts } from '../services/daily-post-service.js';
import { getPhotoStatus } from '../services/photo-policy.js';
import { createNotification } from '../services/stakes.js';
import { saveImageUpload } from '../services/upload-service.js';
import { normalizeUserPreferences } from '../services/user-preferences.js';

export interface SocialRoutesOptions {
  prisma: PrismaClient;
  env: AppEnv;
}

const PHOTO_URL_PREFIX = '/uploads/photos/';
const photoUrlSchema = z
  .string()
  .max(300)
  .refine((v) => v.startsWith(PHOTO_URL_PREFIX) && !v.includes('..'), 'Invalid photo URL');

const guildParam = z.object({ guildId: z.string().uuid() });
const guildPostParam = z.object({ guildId: z.string().uuid(), postId: z.string().uuid() });
const compParam = z.object({ competitionId: z.string().uuid() });
const suggestionParam = z.object({
  competitionId: z.string().uuid(),
  suggestionId: z.string().uuid(),
});

const limitQuery = z.object({ limit: z.coerce.number().int().min(1).max(100).default(30) });

const createPostSchema = z
  .object({
    text: blankOrNullToNull(z.string().trim().max(1000)),
    imageUrl: blankOrNullToNull(photoUrlSchema),
    competitionId: blankOrNullToNull(z.string().uuid()),
  })
  .refine((v) => v.text || v.imageUrl, { message: 'A post needs text or a photo' });

const patchPostSchema = z.object({ isVisible: z.boolean() });

const createProgressPhotoSchema = z.object({
  imageUrl: photoUrlSchema,
  caption: blankOrNullToNull(z.string().trim().max(300)),
  shareToGuild: nullToUndefined(z.boolean().optional()),
});

const createSuggestionSchema = z.object({
  kind: z.enum(['PENALTY', 'PRIZE']),
  text: z.string().trim().min(2).max(200),
});

const resolveSuggestionSchema = z.object({ accept: z.boolean() });


export const socialRoutes: FastifyPluginAsync<SocialRoutesOptions> = async (fastify, opts) => {
  fastify.addHook('preHandler', fastify.authenticate);
  const { prisma } = opts;

  const userSelect = { id: true, displayName: true, username: true, avatarUrl: true } as const;

  async function isGuildMember(guildId: string, userId: string) {
    return prisma.guildMember.findUnique({
      where: { guildId_userId: { guildId, userId } },
      select: { role: true },
    });
  }

  // ---- Uploads -----------------------------------------------------------------------------

  fastify.post('/api/v1/uploads/photo', async (request, reply) => {
    const file = await request.file();
    if (!file) return reply.code(400).send({ error: 'Bad Request', message: 'Missing image file' });
    try {
      const url = await saveImageUpload(file, opts.env.UPLOAD_DIR, opts.env.UPLOAD_MAX_SIZE_MB, 'photos');
      return reply.code(201).send({ url });
    } catch (err) {
      return reply.code(400).send({
        error: 'Upload Failed',
        message: err instanceof Error ? err.message : 'Invalid upload',
      });
    }
  });

  // ---- Guild activity board ----------------------------------------------------------------

  fastify.get('/api/v1/guilds/:guildId/posts', async (request, reply) => {
    const params = guildParam.safeParse(request.params);
    const query = limitQuery.safeParse(request.query);
    if (!params.success || !query.success) return reply.code(400).send({ error: 'Invalid request' });
    const { guildId } = params.data;

    if (!(await isGuildMember(guildId, request.user.id))) {
      return reply.code(403).send({ error: 'Forbidden' });
    }

    const viewer = await prisma.user.findUniqueOrThrow({
      where: { id: request.user.id },
      select: { preferences: true },
    });
    if (!normalizeUserPreferences(viewer.preferences).showGuildBoard) {
      return { boardHidden: true, posts: [] };
    }

    const posts = await prisma.guildPost.findMany({
      where: {
        guildId,
        OR: [{ isVisible: true }, { authorId: request.user.id }],
      },
      include: { author: { select: userSelect } },
      orderBy: { createdAt: 'desc' },
      take: query.data.limit,
    });

    // Daily challenge posts need a caption here, and drop off once nothing is left to show.
    const daily = posts.filter((p) => p.localDate);
    const loaded = await loadDailyPosts(prisma, daily, request.user.id);
    const views = new Map(daily.map((p, i) => [p.id, loaded[i]]));
    const shown = posts.map((p) => {
      if (!p.localDate) return p;
      const view = views.get(p.id)?.view;
      return view ? { ...p, text: p.text ?? `${view.competition.name}: finished the day` } : null;
    });

    return {
      boardHidden: false,
      posts: shown.filter((p) => p !== null).map((p) => ({
        id: p.id,
        author: p.author,
        text: p.text,
        imageUrl: p.imageUrl,
        competitionId: p.competitionId,
        isVisible: p.isVisible,
        isMine: p.authorId === request.user.id,
        createdAt: p.createdAt.toISOString(),
      })),
    };
  });

  fastify.post('/api/v1/guilds/:guildId/posts', async (request, reply) => {
    const params = guildParam.safeParse(request.params);
    const body = createPostSchema.safeParse(request.body);
    if (!params.success) return reply.code(400).send({ error: 'Invalid guildId' });
    if (!body.success) {
      return reply.code(400).send({ error: 'Validation Error', details: body.error.flatten() });
    }
    if (!(await isGuildMember(params.data.guildId, request.user.id))) {
      return reply.code(403).send({ error: 'Forbidden' });
    }

    const post = await prisma.guildPost.create({
      data: {
        guildId: params.data.guildId,
        authorId: request.user.id,
        text: body.data.text ?? null,
        imageUrl: body.data.imageUrl ?? null,
        competitionId: body.data.competitionId ?? null,
      },
      include: { author: { select: userSelect } },
    });

    return reply.code(201).send({
      id: post.id,
      author: post.author,
      text: post.text,
      imageUrl: post.imageUrl,
      competitionId: post.competitionId,
      isVisible: post.isVisible,
      isMine: true,
      createdAt: post.createdAt.toISOString(),
    });
  });

  fastify.patch('/api/v1/guilds/:guildId/posts/:postId', async (request, reply) => {
    const params = guildPostParam.safeParse(request.params);
    const body = patchPostSchema.safeParse(request.body);
    if (!params.success || !body.success) return reply.code(400).send({ error: 'Invalid request' });

    const post = await prisma.guildPost.findFirst({
      where: { id: params.data.postId, guildId: params.data.guildId },
    });
    if (!post) return reply.code(404).send({ error: 'Not Found' });
    if (post.authorId !== request.user.id) {
      return reply.code(403).send({ error: 'Forbidden', message: 'Only the author can change visibility' });
    }
    const updated = await prisma.guildPost.update({
      where: { id: post.id },
      data: { isVisible: body.data.isVisible },
    });
    return { id: updated.id, isVisible: updated.isVisible };
  });

  fastify.delete('/api/v1/guilds/:guildId/posts/:postId', async (request, reply) => {
    const params = guildPostParam.safeParse(request.params);
    if (!params.success) return reply.code(400).send({ error: 'Invalid request' });

    const post = await prisma.guildPost.findFirst({
      where: { id: params.data.postId, guildId: params.data.guildId },
    });
    if (!post) return reply.code(404).send({ error: 'Not Found' });
    const membership = await isGuildMember(post.guildId, request.user.id);
    const canModerate =
      request.user.isAdmin || membership?.role === 'OWNER' || membership?.role === 'ADMIN';
    if (post.authorId !== request.user.id && !canModerate) {
      return reply.code(403).send({ error: 'Forbidden' });
    }
    await prisma.guildPost.delete({ where: { id: post.id } });
    return reply.code(204).send();
  });

  // ---- Progress photos ---------------------------------------------------------------------

  fastify.get('/api/v1/competitions/:competitionId/photo-status', async (request, reply) => {
    const params = compParam.safeParse(request.params);
    if (!params.success) return reply.code(400).send({ error: 'Invalid competitionId' });
    const competition = await prisma.competition.findUnique({
      where: { id: params.data.competitionId },
      select: { id: true, photoPolicy: true },
    });
    if (!competition) return reply.code(404).send({ error: 'Not Found' });
    return getPhotoStatus(prisma, competition, request.user.id);
  });

  fastify.get('/api/v1/competitions/:competitionId/progress-photos', async (request, reply) => {
    const params = compParam.safeParse(request.params);
    const query = limitQuery.safeParse(request.query);
    if (!params.success || !query.success) return reply.code(400).send({ error: 'Invalid request' });

    const competition = await prisma.competition.findUnique({
      where: { id: params.data.competitionId },
      include: { participants: { select: { userId: true } } },
    });
    if (!competition) return reply.code(404).send({ error: 'Not Found' });
    const participant = competition.participants.some((p) => p.userId === request.user.id);
    const member = competition.guildId
      ? await isGuildMember(competition.guildId, request.user.id)
      : null;
    if (!participant && !member) return reply.code(403).send({ error: 'Forbidden' });

    const photos = await prisma.progressPhoto.findMany({
      where: { competitionId: competition.id },
      include: { user: { select: userSelect } },
      orderBy: { createdAt: 'desc' },
      take: query.data.limit,
    });
    return {
      photos: photos.map((p) => ({
        id: p.id,
        user: p.user,
        imageUrl: p.imageUrl,
        caption: p.caption,
        createdAt: p.createdAt.toISOString(),
      })),
    };
  });

  fastify.post('/api/v1/competitions/:competitionId/progress-photos', async (request, reply) => {
    const params = compParam.safeParse(request.params);
    const body = createProgressPhotoSchema.safeParse(request.body);
    if (!params.success) return reply.code(400).send({ error: 'Invalid competitionId' });
    if (!body.success) {
      return reply.code(400).send({ error: 'Validation Error', details: body.error.flatten() });
    }

    const competition = await prisma.competition.findUnique({
      where: { id: params.data.competitionId },
      include: { participants: { where: { userId: request.user.id }, select: { userId: true } } },
    });
    if (!competition) return reply.code(404).send({ error: 'Not Found' });
    if (competition.participants.length === 0) {
      return reply.code(403).send({ error: 'Forbidden', message: 'Join the challenge first' });
    }

    const photo = await prisma.progressPhoto.create({
      data: {
        userId: request.user.id,
        competitionId: competition.id,
        imageUrl: body.data.imageUrl,
        caption: body.data.caption ?? null,
      },
    });

    let postId: string | null = null;
    if (competition.guildId) {
      const me = await prisma.user.findUniqueOrThrow({
        where: { id: request.user.id },
        select: { preferences: true },
      });
      const share =
        body.data.shareToGuild ?? normalizeUserPreferences(me.preferences).shareProgressPhotos;
      if (share) {
        const post = await prisma.guildPost.create({
          data: {
            guildId: competition.guildId,
            authorId: request.user.id,
            text: body.data.caption ?? `Progress update for "${competition.name}"`,
            imageUrl: body.data.imageUrl,
            competitionId: competition.id,
            progressPhotoId: photo.id,
          },
        });
        postId = post.id;
      }
    }

    return reply.code(201).send({
      id: photo.id,
      imageUrl: photo.imageUrl,
      caption: photo.caption,
      createdAt: photo.createdAt.toISOString(),
      guildPostId: postId,
    });
  });

  // ---- Stake suggestions (custom prizes / penalties) ---------------------------------------

  fastify.get('/api/v1/competitions/:competitionId/suggestions', async (request, reply) => {
    const params = compParam.safeParse(request.params);
    if (!params.success) return reply.code(400).send({ error: 'Invalid competitionId' });
    const competition = await prisma.competition.findUnique({
      where: { id: params.data.competitionId },
      select: { id: true, creatorId: true },
    });
    if (!competition) return reply.code(404).send({ error: 'Not Found' });

    const isCreator = competition.creatorId === request.user.id;
    const suggestions = await prisma.stakeSuggestion.findMany({
      where: {
        competitionId: competition.id,
        ...(isCreator ? {} : { userId: request.user.id }),
      },
      include: { user: { select: userSelect } },
      orderBy: { createdAt: 'desc' },
      take: 100,
    });
    return {
      suggestions: suggestions.map((s) => ({
        id: s.id,
        kind: s.kind,
        text: s.text,
        status: s.status,
        user: s.user,
        createdAt: s.createdAt.toISOString(),
      })),
    };
  });

  fastify.post('/api/v1/competitions/:competitionId/suggestions', async (request, reply) => {
    const params = compParam.safeParse(request.params);
    const body = createSuggestionSchema.safeParse(request.body);
    if (!params.success) return reply.code(400).send({ error: 'Invalid competitionId' });
    if (!body.success) {
      return reply.code(400).send({ error: 'Validation Error', details: body.error.flatten() });
    }

    const competition = await prisma.competition.findUnique({
      where: { id: params.data.competitionId },
      include: { participants: { where: { userId: request.user.id }, select: { userId: true } } },
    });
    if (!competition) return reply.code(404).send({ error: 'Not Found' });
    if (competition.stakeType !== 'CUSTOM') {
      return reply.code(400).send({
        error: 'Bad Request',
        message: 'Only custom prize/penalty challenges accept suggestions',
      });
    }
    if (competition.status === 'COMPLETED' || competition.status === 'CANCELLED') {
      return reply.code(400).send({ error: 'Bad Request', message: 'Challenge is closed' });
    }
    if (competition.participants.length === 0) {
      return reply.code(403).send({ error: 'Forbidden', message: 'Join the challenge first' });
    }
    if (competition.creatorId === request.user.id) {
      return reply.code(400).send({ error: 'Bad Request', message: 'You are the creator: edit it directly' });
    }

    const suggestion = await prisma.stakeSuggestion.create({
      data: {
        competitionId: competition.id,
        userId: request.user.id,
        kind: body.data.kind,
        text: body.data.text,
      },
    });

    await createNotification(prisma, {
      userId: competition.creatorId,
      type: 'STAKE_SUGGESTION',
      title: `New ${body.data.kind === 'PENALTY' ? 'penalty' : 'prize'} idea`,
      body: `${request.user.displayName} suggested for "${competition.name}": ${body.data.text}`,
      data: { competitionId: competition.id, suggestionId: suggestion.id },
    });

    return reply.code(201).send({
      id: suggestion.id,
      kind: suggestion.kind,
      text: suggestion.text,
      status: suggestion.status,
    });
  });

  fastify.post(
    '/api/v1/competitions/:competitionId/suggestions/:suggestionId/resolve',
    async (request, reply) => {
      const params = suggestionParam.safeParse(request.params);
      const body = resolveSuggestionSchema.safeParse(request.body);
      if (!params.success || !body.success) return reply.code(400).send({ error: 'Invalid request' });

      const competition = await prisma.competition.findUnique({
        where: { id: params.data.competitionId },
      });
      if (!competition) return reply.code(404).send({ error: 'Not Found' });
      if (competition.creatorId !== request.user.id) {
        return reply.code(403).send({ error: 'Forbidden', message: 'Only the creator can respond' });
      }
      const suggestion = await prisma.stakeSuggestion.findFirst({
        where: { id: params.data.suggestionId, competitionId: competition.id },
      });
      if (!suggestion) return reply.code(404).send({ error: 'Not Found' });
      if (suggestion.status !== 'PENDING') {
        return reply.code(400).send({ error: 'Bad Request', message: 'Already resolved' });
      }

      const accept = body.data.accept;
      await prisma.$transaction(async (tx) => {
        await tx.stakeSuggestion.update({
          where: { id: suggestion.id },
          data: { status: accept ? 'ACCEPTED' : 'DECLINED', resolvedAt: new Date() },
        });
        if (accept) {
          const field = suggestion.kind === 'PENALTY' ? 'penaltyText' : 'prizeText';
          const current = competition[field];
          const merged = current ? `${current}; ${suggestion.text}` : suggestion.text;
          await tx.competition.update({
            where: { id: competition.id },
            data: { [field]: merged.slice(0, 400) },
          });
        }
        await createNotification(tx, {
          userId: suggestion.userId,
          type: 'STAKE_SUGGESTION_RESULT',
          title: accept ? 'Idea accepted' : 'Idea declined',
          body: `Your ${suggestion.kind === 'PENALTY' ? 'penalty' : 'prize'} idea for "${competition.name}" was ${accept ? 'accepted' : 'declined'}.`,
          data: { competitionId: competition.id },
        });
      });

      return { id: suggestion.id, status: accept ? 'ACCEPTED' : 'DECLINED' };
    },
  );

  // ---- Notifications -----------------------------------------------------------------------

  fastify.get('/api/v1/notifications', async (request) => {
    const [items, unread] = await Promise.all([
      prisma.notification.findMany({
        where: { userId: request.user.id },
        orderBy: { createdAt: 'desc' },
        take: 50,
      }),
      prisma.notification.count({ where: { userId: request.user.id, readAt: null } }),
    ]);
    return {
      unreadCount: unread,
      notifications: items.map((n) => ({
        id: n.id,
        type: n.type,
        title: n.title,
        body: n.body,
        data: n.data,
        read: Boolean(n.readAt),
        createdAt: n.createdAt.toISOString(),
      })),
    };
  });

  fastify.post('/api/v1/notifications/read', async (request) => {
    const result = await prisma.notification.updateMany({
      where: { userId: request.user.id, readAt: null },
      data: { readAt: new Date() },
    });
    return { updated: result.count };
  });
};
