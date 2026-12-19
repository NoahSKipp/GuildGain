import crypto from 'node:crypto';
import type { GuildRole, PrismaClient } from '@prisma/client';
import type { FastifyPluginAsync } from 'fastify';
import type { Redis } from 'ioredis';
import { z } from 'zod';
import type { AppEnv } from '../config/env.js';
import { blankOrNullToNull, nullToUndefined } from '../lib/zod-helpers.js';
import { invalidateGuildLeaderboardCache } from '../lib/redis.js';
import { saveAvatarUpload } from '../services/upload-service.js';

export interface GuildRoutesOptions {
  prisma: PrismaClient;
  redis: Redis | null;
  env: AppEnv;
}

const createGuildSchema = z.object({
  name: z.string().trim().min(2).max(64),
  description: blankOrNullToNull(z.string().trim().max(280)),
});

const updateGuildSchema = z.object({
  name: nullToUndefined(z.string().trim().min(2).max(64).optional()),
  description: blankOrNullToNull(z.string().trim().max(280)),
});

const joinGuildSchema = z.object({
  inviteCode: z.string().trim().min(4).max(32),
});

const roleUpdateSchema = z.object({
  role: z.enum(['ADMIN', 'MEMBER']),
});

const guildIdParamSchema = z.object({ guildId: z.string().uuid() });
const memberParamSchema = z.object({
  guildId: z.string().uuid(),
  userId: z.string().uuid(),
});

const leaderboardQuerySchema = z.object({
  scope: z.enum(['all_time', 'monthly', 'streaks']).default('all_time'),
});

const feedQuerySchema = z.object({
  limit: z.coerce.number().int().min(1).max(100).default(30),
});

function generateInviteCode(): string {
  return crypto.randomBytes(4).toString('hex').toUpperCase();
}

export const guildRoutes: FastifyPluginAsync<GuildRoutesOptions> = async (fastify, opts) => {
  fastify.addHook('preHandler', fastify.authenticate);

  async function requireMembership(guildId: string, userId: string) {
    return opts.prisma.guildMember.findUnique({
      where: { guildId_userId: { guildId, userId } },
    });
  }

  fastify.get('/api/v1/guilds', async (request) => {
    const memberships = await opts.prisma.guildMember.findMany({
      where: { userId: request.user.id },
      include: {
        guild: {
          include: {
            _count: {
              select: {
                members: true,
                competitions: { where: { status: 'ACTIVE' } },
              },
            },
          },
        },
      },
      orderBy: { joinedAt: 'desc' },
    });

    return {
      guilds: memberships.map((m) => ({
        id: m.guild.id,
        name: m.guild.name,
        description: m.guild.description,
        avatarUrl: m.guild.avatarUrl,
        inviteCode: m.guild.inviteCode,
        inviteLink: `guildgain://guild/join/${m.guild.inviteCode}`,
        webInviteLink: `${opts.env.PUBLIC_BASE_URL.replace(/\/$/, '')}/join/${m.guild.inviteCode}`,
        ownerId: m.guild.ownerId,
        myRole: m.role,
        memberCount: m.guild._count.members,
        activeCompetitionsCount: m.guild._count.competitions,
        createdAt: m.guild.createdAt.toISOString(),
      })),
    };
  });

  fastify.post('/api/v1/guilds', async (request, reply) => {
    const parsed = createGuildSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'Validation Error', details: parsed.error.flatten() });
    }

    const inviteCode = generateInviteCode();
    const guild = await opts.prisma.$transaction(async (tx) => {
      const created = await tx.guild.create({
        data: {
          name: parsed.data.name,
          description: parsed.data.description ?? null,
          inviteCode,
          ownerId: request.user.id,
        },
      });
      await tx.guildMember.create({
        data: {
          guildId: created.id,
          userId: request.user.id,
          role: 'OWNER',
        },
      });
      await tx.guildEvent.create({
        data: {
          guildId: created.id,
          actorUserId: request.user.id,
          eventType: 'GUILD_CREATED',
          summary: `${request.user.displayName} founded ${created.name}.`,
        },
      });
      return created;
    });

    return reply.code(201).send({
      id: guild.id,
      name: guild.name,
      description: guild.description,
      avatarUrl: guild.avatarUrl,
      inviteCode: guild.inviteCode,
      inviteLink: `guildgain://guild/join/${guild.inviteCode}`,
      webInviteLink: `${opts.env.PUBLIC_BASE_URL.replace(/\/$/, '')}/join/${guild.inviteCode}`,
      ownerId: guild.ownerId,
      myRole: 'OWNER',
      memberCount: 1,
      activeCompetitionsCount: 0,
      createdAt: guild.createdAt.toISOString(),
    });
  });

  fastify.post('/api/v1/guilds/join', async (request, reply) => {
    const parsed = joinGuildSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'Validation Error', details: parsed.error.flatten() });
    }

    const code = parsed.data.inviteCode.toUpperCase();
    const guild = await opts.prisma.guild.findUnique({ where: { inviteCode: code } });
    if (!guild) {
      return reply.code(404).send({ error: 'Not Found', message: 'Invalid invite code' });
    }

    const existing = await requireMembership(guild.id, request.user.id);
    if (!existing) {
      await opts.prisma.$transaction([
        opts.prisma.guildMember.create({
          data: {
            guildId: guild.id,
            userId: request.user.id,
            role: 'MEMBER',
          },
        }),
        opts.prisma.guildEvent.create({
          data: {
            guildId: guild.id,
            actorUserId: request.user.id,
            eventType: 'MEMBER_JOINED',
            summary: `${request.user.displayName} joined the guild.`,
          },
        }),
      ]);
      await invalidateGuildLeaderboardCache(opts.redis, guild.id);
    }

    return {
      guildId: guild.id,
      name: guild.name,
      role: existing?.role ?? 'MEMBER',
      alreadyMember: Boolean(existing),
    };
  });

  fastify.get('/api/v1/guilds/:guildId', async (request, reply) => {
    const parsed = guildIdParamSchema.safeParse(request.params);
    if (!parsed.success) return reply.code(400).send({ error: 'Invalid guildId' });

    const membership = await requireMembership(parsed.data.guildId, request.user.id);
    if (!membership) {
      return reply.code(403).send({ error: 'Forbidden', message: 'You are not a member of this guild' });
    }

    const guild = await opts.prisma.guild.findUnique({
      where: { id: parsed.data.guildId },
      include: {
        members: {
          include: {
            user: {
              select: {
                id: true,
                username: true,
                displayName: true,
                avatarUrl: true,
                totalXp: true,
                level: true,
                currentStreak: true,
              },
            },
          },
          orderBy: { joinedAt: 'asc' },
        },
        _count: { select: { competitions: { where: { status: 'ACTIVE' } } } },
      },
    });

    if (!guild) return reply.code(404).send({ error: 'Not Found' });

    return {
      id: guild.id,
      name: guild.name,
      description: guild.description,
      avatarUrl: guild.avatarUrl,
      inviteCode: guild.inviteCode,
      inviteLink: `guildgain://guild/join/${guild.inviteCode}`,
      webInviteLink: `${opts.env.PUBLIC_BASE_URL.replace(/\/$/, '')}/join/${guild.inviteCode}`,
      ownerId: guild.ownerId,
      myRole: membership.role,
      activeCompetitionsCount: guild._count.competitions,
      createdAt: guild.createdAt.toISOString(),
      members: guild.members.map((m) => ({
        userId: m.userId,
        role: m.role,
        joinedAt: m.joinedAt.toISOString(),
        username: m.user.username,
        displayName: m.user.displayName,
        avatarUrl: m.user.avatarUrl,
        totalXp: m.user.totalXp,
        level: m.user.level,
        currentStreak: m.user.currentStreak,
      })),
    };
  });

  fastify.patch('/api/v1/guilds/:guildId', async (request, reply) => {
    const paramParsed = guildIdParamSchema.safeParse(request.params);
    if (!paramParsed.success) return reply.code(400).send({ error: 'Invalid guildId' });

    const bodyParsed = updateGuildSchema.safeParse(request.body);
    if (!bodyParsed.success) {
      return reply.code(400).send({ error: 'Validation Error', details: bodyParsed.error.flatten() });
    }

    const membership = await requireMembership(paramParsed.data.guildId, request.user.id);
    if (!membership || (membership.role !== 'OWNER' && membership.role !== 'ADMIN')) {
      return reply.code(403).send({ error: 'Forbidden', message: 'OWNER or ADMIN role required' });
    }

    const updated = await opts.prisma.guild.update({
      where: { id: paramParsed.data.guildId },
      data: {
        ...(bodyParsed.data.name !== undefined ? { name: bodyParsed.data.name } : {}),
        ...(bodyParsed.data.description !== undefined ? { description: bodyParsed.data.description } : {}),
      },
    });

    return {
      id: updated.id,
      name: updated.name,
      description: updated.description,
      avatarUrl: updated.avatarUrl,
    };
  });

  fastify.post('/api/v1/guilds/:guildId/avatar', async (request, reply) => {
    const paramParsed = guildIdParamSchema.safeParse(request.params);
    if (!paramParsed.success) return reply.code(400).send({ error: 'Invalid guildId' });

    const membership = await requireMembership(paramParsed.data.guildId, request.user.id);
    if (!membership || (membership.role !== 'OWNER' && membership.role !== 'ADMIN')) {
      return reply.code(403).send({ error: 'Forbidden', message: 'OWNER or ADMIN role required' });
    }

    const file = await request.file();
    if (!file) {
      return reply.code(400).send({ error: 'Bad Request', message: 'Missing image file' });
    }

    try {
      const avatarUrl = await saveAvatarUpload(file, opts.env.UPLOAD_DIR, opts.env.UPLOAD_MAX_SIZE_MB);
      await opts.prisma.guild.update({
        where: { id: paramParsed.data.guildId },
        data: { avatarUrl },
      });
      return { avatarUrl };
    } catch (err) {
      return reply.code(400).send({
        error: 'Upload Failed',
        message: err instanceof Error ? err.message : 'Invalid upload',
      });
    }
  });

  fastify.post('/api/v1/guilds/:guildId/invite-code/rotate', async (request, reply) => {
    const paramParsed = guildIdParamSchema.safeParse(request.params);
    if (!paramParsed.success) return reply.code(400).send({ error: 'Invalid guildId' });

    const membership = await requireMembership(paramParsed.data.guildId, request.user.id);
    if (!membership || (membership.role !== 'OWNER' && membership.role !== 'ADMIN')) {
      return reply.code(403).send({ error: 'Forbidden', message: 'OWNER or ADMIN role required' });
    }

    const inviteCode = generateInviteCode();
    await opts.prisma.guild.update({
      where: { id: paramParsed.data.guildId },
      data: { inviteCode },
    });

    return {
      inviteCode,
      inviteLink: `guildgain://guild/join/${inviteCode}`,
      webInviteLink: `${opts.env.PUBLIC_BASE_URL.replace(/\/$/, '')}/join/${inviteCode}`,
    };
  });

  fastify.patch('/api/v1/guilds/:guildId/members/:userId', async (request, reply) => {
    const paramParsed = memberParamSchema.safeParse(request.params);
    if (!paramParsed.success) return reply.code(400).send({ error: 'Invalid params' });

    const bodyParsed = roleUpdateSchema.safeParse(request.body);
    if (!bodyParsed.success) return reply.code(400).send({ error: 'Invalid role' });

    const actor = await requireMembership(paramParsed.data.guildId, request.user.id);
    if (!actor || actor.role !== 'OWNER') {
      return reply.code(403).send({ error: 'Forbidden', message: 'Only the guild OWNER can change roles' });
    }
    if (paramParsed.data.userId === request.user.id) {
      return reply.code(400).send({ error: 'Bad Request', message: 'Cannot change OWNER role' });
    }

    await opts.prisma.guildMember.update({
      where: {
        guildId_userId: {
          guildId: paramParsed.data.guildId,
          userId: paramParsed.data.userId,
        },
      },
      data: { role: bodyParsed.data.role as GuildRole },
    });

    return { userId: paramParsed.data.userId, role: bodyParsed.data.role };
  });

  fastify.delete('/api/v1/guilds/:guildId/members/:userId', async (request, reply) => {
    const paramParsed = memberParamSchema.safeParse(request.params);
    if (!paramParsed.success) return reply.code(400).send({ error: 'Invalid params' });

    const { guildId, userId } = paramParsed.data;
    const actor = await requireMembership(guildId, request.user.id);
    if (!actor) return reply.code(403).send({ error: 'Forbidden' });

    const target = await requireMembership(guildId, userId);
    if (!target) return reply.code(404).send({ error: 'Member not found' });

    if (target.role === 'OWNER') {
      return reply.code(400).send({ error: 'Bad Request', message: 'Guild OWNER cannot be removed' });
    }

    const isSelf = userId === request.user.id;
    const canKick = actor.role === 'OWNER' || (actor.role === 'ADMIN' && target.role === 'MEMBER');
    if (!isSelf && !canKick) {
      return reply.code(403).send({ error: 'Forbidden' });
    }

    await opts.prisma.guildMember.delete({
      where: { guildId_userId: { guildId, userId } },
    });
    await invalidateGuildLeaderboardCache(opts.redis, guildId);

    return { removed: true };
  });

  fastify.get('/api/v1/guilds/:guildId/leaderboard', async (request, reply) => {
    const paramParsed = guildIdParamSchema.safeParse(request.params);
    if (!paramParsed.success) return reply.code(400).send({ error: 'Invalid guildId' });

    const queryParsed = leaderboardQuerySchema.safeParse(request.query);
    if (!queryParsed.success) return reply.code(400).send({ error: 'Invalid scope' });

    const { guildId } = paramParsed.data;
    const { scope } = queryParsed.data;

    const membership = await requireMembership(guildId, request.user.id);
    if (!membership) return reply.code(403).send({ error: 'Forbidden' });

    const cacheKey = `guild:${guildId}:lb:${scope}`;
    if (opts.redis) {
      try {
        const cached = await opts.redis.get(cacheKey);
        if (cached) {
          return JSON.parse(cached);
        }
      } catch {
        // Fallback to DB
      }
    }

    const members = await opts.prisma.guildMember.findMany({
      where: { guildId },
      include: {
        user: {
          select: {
            id: true,
            username: true,
            displayName: true,
            avatarUrl: true,
            totalXp: true,
            level: true,
            currentStreak: true,
            longestStreak: true,
          },
        },
      },
    });

    const monthlyXpByUser = new Map<string, number>();
    if (scope === 'monthly') {
      const monthStart = new Date();
      monthStart.setUTCDate(1);
      monthStart.setUTCHours(0, 0, 0, 0);

      const userIds = members.map((m) => m.userId);
      const sums = await opts.prisma.xpLedger.groupBy({
        by: ['userId'],
        where: {
          userId: { in: userIds },
          createdAt: { gte: monthStart },
        },
        _sum: { amount: true },
      });
      for (const row of sums) {
        monthlyXpByUser.set(row.userId, row._sum.amount ?? 0);
      }
    }

    const entries = members
      .map((m) => {
        const score =
          scope === 'all_time'
            ? m.user.totalXp
            : scope === 'monthly'
              ? (monthlyXpByUser.get(m.userId) ?? 0)
              : m.user.currentStreak;
        return {
          userId: m.userId,
          username: m.user.username,
          displayName: m.user.displayName,
          avatarUrl: m.user.avatarUrl,
          role: m.role,
          level: m.user.level,
          totalXp: m.user.totalXp,
          currentStreak: m.user.currentStreak,
          score,
        };
      })
      .sort((a, b) => b.score - a.score || a.displayName.localeCompare(b.displayName))
      .map((entry, idx) => ({ ...entry, rank: idx + 1 }));

    const response = { guildId, scope, entries };

    if (opts.redis) {
      try {
        await opts.redis.set(cacheKey, JSON.stringify(response), 'EX', 30);
      } catch {
        // Non-fatal
      }
    }

    return response;
  });

  fastify.get('/api/v1/guilds/:guildId/feed', async (request, reply) => {
    const paramParsed = guildIdParamSchema.safeParse(request.params);
    if (!paramParsed.success) return reply.code(400).send({ error: 'Invalid guildId' });

    const queryParsed = feedQuerySchema.safeParse(request.query);
    if (!queryParsed.success) return reply.code(400).send({ error: 'Invalid query' });

    const membership = await requireMembership(paramParsed.data.guildId, request.user.id);
    if (!membership) return reply.code(403).send({ error: 'Forbidden' });

    const events = await opts.prisma.guildEvent.findMany({
      where: { guildId: paramParsed.data.guildId },
      include: {
        actor: {
          select: { id: true, displayName: true, username: true, avatarUrl: true },
        },
      },
      orderBy: { createdAt: 'desc' },
      take: queryParsed.data.limit,
    });

    return {
      events: events.map((e) => ({
        id: e.id,
        eventType: e.eventType,
        summary: e.summary,
        actor: e.actor,
        metadata: e.metadata,
        createdAt: e.createdAt.toISOString(),
      })),
    };
  });
};
