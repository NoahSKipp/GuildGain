import type { Prisma, PrismaClient } from '@prisma/client';
import type { FastifyPluginAsync } from 'fastify';
import { z } from 'zod';
import type { AppEnv } from '../config/env.js';
import { blankOrNullToUndefined } from '../lib/zod-helpers.js';
import { computeUserBadges } from '../services/badge-service.js';
import { saveAvatarUpload } from '../services/upload-service.js';
import {
  mergeUserPreferences,
  normalizeUserPreferences,
  userPreferencesPatchSchema,
} from '../services/user-preferences.js';
import { getLevelProgress } from '../services/xp-engine.js';
import { liveStreak } from '../services/streak-service.js';

export interface UserRoutesOptions {
  prisma: PrismaClient;
  env: AppEnv;
}

const updateMeSchema = z.object({
  displayName: blankOrNullToUndefined(z.string().trim().min(1).max(64)),
  username: blankOrNullToUndefined(
    z
      .string()
      .trim()
      .min(3)
      .max(32)
      .regex(/^[a-zA-Z0-9_.-]+$/, 'Username may only contain letters, numbers, _, ., -'),
  ),
  preferences: userPreferencesPatchSchema.nullable().optional(),
});

const xpHistoryQuerySchema = z.object({
  limit: z.coerce.number().int().min(1).max(100).default(30),
});

const searchUsersQuerySchema = z.object({
  q: z.string().trim().min(2).max(64),
});

export const userRoutes: FastifyPluginAsync<UserRoutesOptions> = async (fastify, opts) => {
  fastify.addHook('preHandler', fastify.authenticate);

  fastify.get('/api/v1/me', async (request) => {
    const userId = request.user.id;
    const [freshUser, badges, activeCompetitions, competitionsWon, guildsCount] =
      await Promise.all([
        opts.prisma.user.findUniqueOrThrow({ where: { id: userId } }),
        computeUserBadges(opts.prisma, userId),
        opts.prisma.competitionParticipant.count({
          where: { userId, competition: { status: 'ACTIVE' } },
        }),
        opts.prisma.competitionParticipant.count({
          where: {
            userId,
            finalRank: 1,
            isEliminated: false,
            competition: { status: 'COMPLETED', winnerUserId: { not: null } },
          },
        }),
        opts.prisma.guildMember.count({ where: { userId } }),
      ]);

    return {
      user: {
        id: freshUser.id,
        username: freshUser.username,
        displayName: freshUser.displayName,
        email: freshUser.email,
        avatarUrl: freshUser.avatarUrl,
        isAdmin: freshUser.isAdmin,
        totalXp: freshUser.totalXp,
        level: freshUser.level,
        currentStreak: liveStreak(freshUser),
        longestStreak: freshUser.longestStreak,
        lastActivityDate: freshUser.lastActivityDate?.toISOString() ?? null,
        preferences: normalizeUserPreferences(freshUser.preferences),
        createdAt: freshUser.createdAt.toISOString(),
      },
      levelProgress: getLevelProgress(freshUser.totalXp),
      badges,
      stats: {
        activeCompetitions,
        competitionsWon,
        guildsCount,
      },
    };
  });

  fastify.get('/api/v1/me/preferences', async (request) => {
    const freshUser = await opts.prisma.user.findUniqueOrThrow({
      where: { id: request.user.id },
      select: { preferences: true },
    });
    return {
      preferences: normalizeUserPreferences(freshUser.preferences),
    };
  });

  fastify.patch('/api/v1/me/preferences', async (request, reply) => {
    const parsed = userPreferencesPatchSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'Validation Error', details: parsed.error.flatten() });
    }

    const current = await opts.prisma.user.findUniqueOrThrow({
      where: { id: request.user.id },
      select: { preferences: true },
    });
    const merged = mergeUserPreferences(current.preferences, parsed.data);

    const updated = await opts.prisma.user.update({
      where: { id: request.user.id },
      data: { preferences: merged as unknown as Prisma.InputJsonValue },
      select: { preferences: true },
    });

    return {
      preferences: normalizeUserPreferences(updated.preferences),
    };
  });

  fastify.patch('/api/v1/me', async (request, reply) => {
    const parsed = updateMeSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'Validation Error', details: parsed.error.flatten() });
    }

    const { displayName, username, preferences } = parsed.data;
    if (username && username.toLowerCase() !== request.user.username.toLowerCase()) {
      const taken = await opts.prisma.user.findUnique({ where: { username: username.toLowerCase() } });
      if (taken && taken.id !== request.user.id) {
        return reply.code(409).send({ error: 'Conflict', message: 'Username already taken' });
      }
    }

    let nextPreferences: Prisma.InputJsonValue | undefined;
    if (preferences) {
      const current = await opts.prisma.user.findUniqueOrThrow({
        where: { id: request.user.id },
        select: { preferences: true },
      });
      nextPreferences = mergeUserPreferences(current.preferences, preferences) as unknown as Prisma.InputJsonValue;
    }

    const updated = await opts.prisma.user.update({
      where: { id: request.user.id },
      data: {
        ...(displayName !== undefined ? { displayName } : {}),
        ...(username !== undefined ? { username: username.toLowerCase() } : {}),
        ...(nextPreferences !== undefined ? { preferences: nextPreferences } : {}),
      },
    });

    return {
      user: {
        id: updated.id,
        username: updated.username,
        displayName: updated.displayName,
        email: updated.email,
        avatarUrl: updated.avatarUrl,
        isAdmin: updated.isAdmin,
        totalXp: updated.totalXp,
        level: updated.level,
        currentStreak: liveStreak(updated),
        longestStreak: updated.longestStreak,
        preferences: normalizeUserPreferences(updated.preferences),
      },
    };
  });

  fastify.post('/api/v1/me/avatar', async (request, reply) => {
    const file = await request.file();
    if (!file) {
      return reply.code(400).send({ error: 'Bad Request', message: 'Missing image file' });
    }

    try {
      const avatarUrl = await saveAvatarUpload(file, opts.env.UPLOAD_DIR, opts.env.UPLOAD_MAX_SIZE_MB);
      const updated = await opts.prisma.user.update({
        where: { id: request.user.id },
        data: { avatarUrl },
      });
      return { avatarUrl: updated.avatarUrl };
    } catch (err) {
      return reply.code(400).send({
        error: 'Upload Failed',
        message: err instanceof Error ? err.message : 'Invalid upload',
      });
    }
  });

  fastify.get('/api/v1/me/xp-history', async (request, reply) => {
    const parsed = xpHistoryQuerySchema.safeParse(request.query);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'Validation Error', details: parsed.error.flatten() });
    }

    const entries = await opts.prisma.xpLedger.findMany({
      where: { userId: request.user.id },
      include: {
        competition: { select: { id: true, name: true, sportCategory: true } },
      },
      orderBy: { createdAt: 'desc' },
      take: parsed.data.limit,
    });

    return {
      entries: entries.map((e) => ({
        id: e.id,
        amount: e.amount,
        reason: e.reason,
        competitionId: e.competitionId,
        competitionName: e.competition?.name ?? null,
        sportCategory: e.competition?.sportCategory ?? null,
        createdAt: e.createdAt.toISOString(),
      })),
    };
  });

  fastify.get('/api/v1/users/search', async (request, reply) => {
    const parsed = searchUsersQuerySchema.safeParse(request.query);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'Validation Error', details: parsed.error.flatten() });
    }

    const query = parsed.data.q;
    const users = await opts.prisma.user.findMany({
      where: {
        id: { not: request.user.id },
        OR: [
          { username: { contains: query, mode: 'insensitive' } },
          { displayName: { contains: query, mode: 'insensitive' } },
        ],
      },
      select: {
        id: true,
        username: true,
        displayName: true,
        avatarUrl: true,
        totalXp: true,
        level: true,
      },
      take: 20,
    });

    return { users };
  });
};
