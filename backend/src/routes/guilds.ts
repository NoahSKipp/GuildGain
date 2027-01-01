import crypto from 'node:crypto';
import { Prisma, type GuildRole, type PrismaClient } from '@prisma/client';
import type { FastifyPluginAsync } from 'fastify';
import type { Redis } from 'ioredis';
import { z } from 'zod';
import type { AppEnv } from '../config/env.js';
import {
  blankOrNullToNull,
  blankOrNullToUndefined,
  nullToUndefined,
} from '../lib/zod-helpers.js';
import { invalidateGuildLeaderboardCache } from '../lib/redis.js';
import {
  canActorModifyTarget,
  DEFAULT_GUILD_TIERS,
  deriveLegacyRoleFromPermissions,
  ensureDefaultGuildTiers,
  GUILD_PERMISSION_METADATA,
  GUILD_PERMISSIONS,
  guildPermissionSchema,
  hasGuildPermission,
  resolveEffectiveMembership,
  sanitizePermissions,
} from '../services/guild-permissions.js';
import { saveAvatarUpload } from '../services/upload-service.js';
import { liveStreak } from '../services/streak-service.js';

export interface GuildRoutesOptions {
  prisma: PrismaClient;
  redis: Redis | null;
  env: AppEnv;
}

const hexColorSchema = z
  .string()
  .trim()
  .regex(/^#[0-9a-fA-F]{6}$/, 'Color must be a hex code like #14B8A6');

const createGuildSchema = z.object({
  name: z.string().trim().min(2).max(64),
  description: blankOrNullToNull(z.string().trim().max(280)),
  isPublic: nullToUndefined(z.boolean().optional()),
});

const updateGuildSchema = z.object({
  name: nullToUndefined(z.string().trim().min(2).max(64).optional()),
  description: blankOrNullToNull(z.string().trim().max(280)),
  isPublic: nullToUndefined(z.boolean().optional()),
});

const discoverQuerySchema = z.object({
  q: z.string().trim().max(64).optional(),
});

const joinGuildSchema = z.object({
  inviteCode: z.string().trim().min(4).max(32),
});

const roleUpdateSchema = z
  .object({
    role: nullToUndefined(z.enum(['ADMIN', 'MEMBER']).optional()),
    tierId: blankOrNullToUndefined(z.string().uuid()),
  })
  .refine((data) => data.role !== undefined || data.tierId !== undefined, {
    message: 'Provide role or tierId',
  });

const createTierSchema = z.object({
  name: z.string().trim().min(2).max(40),
  description: blankOrNullToNull(z.string().trim().max(160)),
  color: blankOrNullToNull(hexColorSchema),
  position: nullToUndefined(z.number().int().min(0).max(999).default(25)),
  isDefault: nullToUndefined(z.boolean().default(false)),
  permissions: nullToUndefined(z.array(guildPermissionSchema).default([])),
});

const updateTierSchema = z.object({
  name: nullToUndefined(z.string().trim().min(2).max(40).optional()),
  description: blankOrNullToNull(z.string().trim().max(160)),
  color: blankOrNullToNull(hexColorSchema),
  position: nullToUndefined(z.number().int().min(0).max(999).optional()),
  isDefault: nullToUndefined(z.boolean().optional()),
  permissions: nullToUndefined(z.array(guildPermissionSchema).optional()),
});

const guildIdParamSchema = z.object({ guildId: z.string().uuid() });
const tierParamSchema = z.object({
  guildId: z.string().uuid(),
  tierId: z.string().uuid(),
});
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

function isUniqueConstraintError(err: unknown): boolean {
  return (
    err instanceof Prisma.PrismaClientKnownRequestError && err.code === 'P2002'
  );
}

export const guildRoutes: FastifyPluginAsync<GuildRoutesOptions> = async (fastify, opts) => {
  fastify.addHook('preHandler', fastify.authenticate);

  async function requireMembershipWithTier(guildId: string, userId: string) {
    const member = await opts.prisma.guildMember.findUnique({
      where: { guildId_userId: { guildId, userId } },
      include: { tier: true },
    });
    if (!member) return null;
    const defaultTier =
      !member.tier && member.role === 'MEMBER'
        ? await opts.prisma.guildRoleTier.findFirst({ where: { guildId, isDefault: true } })
        : null;
    return {
      member,
      resolved: resolveEffectiveMembership(member, defaultTier),
    };
  }

  function formatInviteFields(inviteCode: string, canInvite: boolean) {
    if (!canInvite) {
      return {
        inviteCode: '',
        inviteLink: '',
        webInviteLink: null as string | null,
      };
    }
    return {
      inviteCode,
      inviteLink: `guildgain://guild/join/${inviteCode}`,
      webInviteLink: `${opts.env.PUBLIC_BASE_URL.replace(/\/$/, '')}/join/${inviteCode}`,
    };
  }

  async function addMemberToGuild(
    guild: { id: string; name: string },
    user: { id: string; username: string },
  ): Promise<{ role: string; alreadyMember: boolean }> {
    const existing = await opts.prisma.guildMember.findUnique({
      where: { guildId_userId: { guildId: guild.id, userId: user.id } },
    });
    if (existing) return { role: existing.role, alreadyMember: true };

    const tiers = await ensureDefaultGuildTiers(opts.prisma, guild.id);
    const defaultTier = tiers.find((t) => t.isDefault) ?? tiers[tiers.length - 1] ?? null;

    await opts.prisma.$transaction([
      opts.prisma.guildMember.create({
        data: {
          guildId: guild.id,
          userId: user.id,
          role: 'MEMBER',
          tierId: defaultTier?.id ?? null,
        },
      }),
      opts.prisma.guildEvent.create({
        data: {
          guildId: guild.id,
          actorUserId: user.id,
          eventType: 'MEMBER_JOINED',
          summary: `${user.username} joined the guild.`,
        },
      }),
    ]);
    await invalidateGuildLeaderboardCache(opts.redis, guild.id);
    return { role: 'MEMBER', alreadyMember: false };
  }

  fastify.get('/api/v1/guilds', async (request) => {
    const memberships = await opts.prisma.guildMember.findMany({
      where: { userId: request.user.id },
      include: {
        tier: true,
        guild: {
          include: {
            roleTiers: {
              where: { isDefault: true },
              take: 1,
            },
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
      guilds: memberships.map((m) => {
        const defaultTier = m.guild.roleTiers[0] ?? null;
        const resolved = resolveEffectiveMembership(m, defaultTier);
        const canInvite = hasGuildPermission(resolved, 'INVITE_MEMBERS') || request.user.isAdmin;
        return {
          id: m.guild.id,
          name: m.guild.name,
          description: m.guild.description,
          avatarUrl: m.guild.avatarUrl,
          isPublic: m.guild.isPublic,
          ...formatInviteFields(m.guild.inviteCode, canInvite),
          ownerId: m.guild.ownerId,
          myRole: m.role,
          myTierId: resolved.tierId,
          myTierName: resolved.tierName,
          myTierColor: resolved.tierColor,
          myPermissions: resolved.permissions,
          canDelete: m.guild.ownerId === request.user.id || request.user.isAdmin,
          memberCount: m.guild._count.members,
          activeCompetitionsCount: m.guild._count.competitions,
          createdAt: m.guild.createdAt.toISOString(),
        };
      }),
    };
  });

  fastify.post('/api/v1/guilds', async (request, reply) => {
    const parsed = createGuildSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'Validation Error', details: parsed.error.flatten() });
    }

    const existingGuild = await opts.prisma.guild.findFirst({
      where: {
        name: { equals: parsed.data.name, mode: 'insensitive' },
      },
      select: { id: true, name: true },
    });
    if (existingGuild) {
      return reply.code(409).send({
        error: 'Conflict',
        message: `A guild named "${existingGuild.name}" already exists. Choose another name or join it with an invite code.`,
      });
    }

    const inviteCode = generateInviteCode();
    const guild = await opts.prisma.$transaction(async (tx) => {
      const created = await tx.guild.create({
        data: {
          name: parsed.data.name,
          description: parsed.data.description ?? null,
          isPublic: parsed.data.isPublic ?? true,
          inviteCode,
          ownerId: request.user.id,
        },
      });
      await tx.guildRoleTier.createMany({
        data: DEFAULT_GUILD_TIERS.map((tier) => ({
          guildId: created.id,
          name: tier.name,
          description: tier.description,
          color: tier.color,
          position: tier.position,
          isDefault: tier.isDefault,
          permissions: tier.permissions,
        })),
        skipDuplicates: true,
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
          summary: `${request.user.username} founded ${created.name}.`,
        },
      });
      return created;
    });

    return reply.code(201).send({
      id: guild.id,
      name: guild.name,
      description: guild.description,
      avatarUrl: guild.avatarUrl,
      isPublic: guild.isPublic,
      ...formatInviteFields(guild.inviteCode, true),
      ownerId: guild.ownerId,
      myRole: 'OWNER',
      myTierId: null,
      myTierName: 'Owner',
      myTierColor: '#F59E0B',
      myPermissions: [...GUILD_PERMISSIONS],
      canDelete: true,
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

    const result = await addMemberToGuild(guild, request.user);
    return {
      guildId: guild.id,
      name: guild.name,
      role: result.role,
      alreadyMember: result.alreadyMember,
    };
  });

  fastify.get('/api/v1/guilds/discover', async (request, reply) => {
    const parsed = discoverQuerySchema.safeParse(request.query);
    if (!parsed.success) return reply.code(400).send({ error: 'Invalid query' });
    const q = parsed.data.q?.trim();

    const guilds = await opts.prisma.guild.findMany({
      where: {
        isPublic: true,
        members: { none: { userId: request.user.id } },
        ...(q ? { name: { contains: q, mode: 'insensitive' as const } } : {}),
      },
      include: {
        _count: {
          select: { members: true, competitions: { where: { status: 'ACTIVE' } } },
        },
      },
      orderBy: { createdAt: 'desc' },
      take: 50,
    });

    return {
      guilds: guilds
        .sort((a, b) => b._count.members - a._count.members)
        .map((g) => ({
          id: g.id,
          name: g.name,
          description: g.description,
          avatarUrl: g.avatarUrl,
          memberCount: g._count.members,
          activeCompetitionsCount: g._count.competitions,
        })),
    };
  });

  fastify.post('/api/v1/guilds/:guildId/join-public', async (request, reply) => {
    const parsed = guildIdParamSchema.safeParse(request.params);
    if (!parsed.success) return reply.code(400).send({ error: 'Invalid guildId' });

    const guild = await opts.prisma.guild.findUnique({ where: { id: parsed.data.guildId } });
    if (!guild) return reply.code(404).send({ error: 'Not Found' });
    if (!guild.isPublic) {
      return reply.code(403).send({
        error: 'Forbidden',
        message: 'This guild is private. Ask a member for an invite code.',
      });
    }

    const result = await addMemberToGuild(guild, request.user);
    return {
      guildId: guild.id,
      name: guild.name,
      role: result.role,
      alreadyMember: result.alreadyMember,
    };
  });

  fastify.get('/api/v1/guilds/:guildId', async (request, reply) => {
    const parsed = guildIdParamSchema.safeParse(request.params);
    if (!parsed.success) return reply.code(400).send({ error: 'Invalid guildId' });

    const { guildId } = parsed.data;
    const access = await requireMembershipWithTier(guildId, request.user.id);
    if (!access) {
      return reply.code(403).send({ error: 'Forbidden', message: 'You are not a member of this guild' });
    }

    const tiers = await ensureDefaultGuildTiers(opts.prisma, guildId);
    const defaultTier = tiers.find((t) => t.isDefault) ?? null;

    const guild = await opts.prisma.guild.findUnique({
      where: { id: guildId },
      include: {
        members: {
          include: {
            tier: true,
            user: {
              select: {
                id: true,
                username: true,
                displayName: true,
                avatarUrl: true,
                totalXp: true,
                level: true,
                currentStreak: true,
                lastActivityDate: true,
                timezone: true,
              },
            },
          },
          orderBy: { joinedAt: 'asc' },
        },
        _count: { select: { competitions: { where: { status: 'ACTIVE' } } } },
      },
    });

    if (!guild) return reply.code(404).send({ error: 'Not Found' });

    const myEntry = guild.members.find((m) => m.userId === request.user.id);
    const myResolved = myEntry ? resolveEffectiveMembership(myEntry, defaultTier) : access.resolved;
    const canInvite = hasGuildPermission(myResolved, 'INVITE_MEMBERS') || request.user.isAdmin;

    const memberCountByTier = new Map<string, number>();
    for (const m of guild.members) {
      if (m.role === 'OWNER') continue;
      const effective = resolveEffectiveMembership(m, defaultTier);
      if (effective.tierId) {
        memberCountByTier.set(effective.tierId, (memberCountByTier.get(effective.tierId) ?? 0) + 1);
      }
    }

    return {
      id: guild.id,
      name: guild.name,
      description: guild.description,
      avatarUrl: guild.avatarUrl,
      isPublic: guild.isPublic,
      ...formatInviteFields(guild.inviteCode, canInvite),
      ownerId: guild.ownerId,
      myRole: access.member.role,
      myTierId: myResolved.tierId,
      myTierName: myResolved.tierName,
      myTierColor: myResolved.tierColor,
      myPermissions: myResolved.permissions,
      canDelete: guild.ownerId === request.user.id || request.user.isAdmin,
      activeCompetitionsCount: guild._count.competitions,
      createdAt: guild.createdAt.toISOString(),
      availablePermissions: GUILD_PERMISSION_METADATA,
      tiers: tiers.map((t) => ({
        id: t.id,
        name: t.name,
        description: t.description,
        color: t.color,
        position: t.position,
        isDefault: t.isDefault,
        permissions: sanitizePermissions(t.permissions),
        memberCount: memberCountByTier.get(t.id) ?? 0,
      })),
      members: guild.members.map((m) => {
        const eff = resolveEffectiveMembership(m, defaultTier);
        return {
          userId: m.userId,
          role: m.role,
          tierId: eff.tierId,
          tierName: eff.tierName,
          tierColor: eff.tierColor,
          permissions: eff.permissions,
          joinedAt: m.joinedAt.toISOString(),
          username: m.user.username,
          displayName: m.user.displayName,
          avatarUrl: m.user.avatarUrl,
          totalXp: m.user.totalXp,
          level: m.user.level,
          currentStreak: liveStreak(m.user),
        };
      }),
    };
  });

  fastify.delete('/api/v1/guilds/:guildId', async (request, reply) => {
    const paramParsed = guildIdParamSchema.safeParse(request.params);
    if (!paramParsed.success) return reply.code(400).send({ error: 'Invalid guildId' });

    const { guildId } = paramParsed.data;
    const guild = await opts.prisma.guild.findUnique({ where: { id: guildId } });
    if (!guild) return reply.code(404).send({ error: 'Not Found' });

    if (guild.ownerId !== request.user.id && !request.user.isAdmin) {
      return reply.code(403).send({
        error: 'Forbidden',
        message: 'Only the guild creator can delete this guild',
      });
    }

    await opts.prisma.guild.delete({ where: { id: guildId } });
    await invalidateGuildLeaderboardCache(opts.redis, guildId);

    return { deleted: true, id: guildId };
  });

  fastify.patch('/api/v1/guilds/:guildId', async (request, reply) => {
    const paramParsed = guildIdParamSchema.safeParse(request.params);
    if (!paramParsed.success) return reply.code(400).send({ error: 'Invalid guildId' });

    const bodyParsed = updateGuildSchema.safeParse(request.body);
    if (!bodyParsed.success) {
      return reply.code(400).send({ error: 'Validation Error', details: bodyParsed.error.flatten() });
    }

    const access = await requireMembershipWithTier(paramParsed.data.guildId, request.user.id);
    if (!request.user.isAdmin && (!access || !hasGuildPermission(access.resolved, 'EDIT_GUILD'))) {
      return reply.code(403).send({ error: 'Forbidden', message: 'EDIT_GUILD permission required' });
    }

    if (bodyParsed.data.name !== undefined) {
      const existingGuild = await opts.prisma.guild.findFirst({
        where: {
          id: { not: paramParsed.data.guildId },
          name: { equals: bodyParsed.data.name, mode: 'insensitive' },
        },
        select: { id: true, name: true },
      });
      if (existingGuild) {
        return reply.code(409).send({
          error: 'Conflict',
          message: `A guild named "${existingGuild.name}" already exists.`,
        });
      }
    }

    const updated = await opts.prisma.guild.update({
      where: { id: paramParsed.data.guildId },
      data: {
        ...(bodyParsed.data.name !== undefined ? { name: bodyParsed.data.name } : {}),
        ...(bodyParsed.data.description !== undefined ? { description: bodyParsed.data.description } : {}),
        ...(bodyParsed.data.isPublic !== undefined ? { isPublic: bodyParsed.data.isPublic } : {}),
      },
    });

    return {
      id: updated.id,
      name: updated.name,
      description: updated.description,
      avatarUrl: updated.avatarUrl,
      isPublic: updated.isPublic,
    };
  });

  fastify.post('/api/v1/guilds/:guildId/avatar', async (request, reply) => {
    const paramParsed = guildIdParamSchema.safeParse(request.params);
    if (!paramParsed.success) return reply.code(400).send({ error: 'Invalid guildId' });

    const access = await requireMembershipWithTier(paramParsed.data.guildId, request.user.id);
    if (!request.user.isAdmin && (!access || !hasGuildPermission(access.resolved, 'EDIT_GUILD'))) {
      return reply.code(403).send({ error: 'Forbidden', message: 'EDIT_GUILD permission required' });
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

    const access = await requireMembershipWithTier(paramParsed.data.guildId, request.user.id);
    if (!request.user.isAdmin && (!access || !hasGuildPermission(access.resolved, 'ROTATE_INVITE_CODE'))) {
      return reply.code(403).send({
        error: 'Forbidden',
        message: 'ROTATE_INVITE_CODE permission required',
      });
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

  // Permission Tier CRUD
  fastify.get('/api/v1/guilds/:guildId/tiers', async (request, reply) => {
    const paramParsed = guildIdParamSchema.safeParse(request.params);
    if (!paramParsed.success) return reply.code(400).send({ error: 'Invalid guildId' });

    const access = await requireMembershipWithTier(paramParsed.data.guildId, request.user.id);
    if (!access && !request.user.isAdmin) {
      return reply.code(403).send({ error: 'Forbidden' });
    }

    const tiers = await ensureDefaultGuildTiers(opts.prisma, paramParsed.data.guildId);
    const members = await opts.prisma.guildMember.findMany({
      where: { guildId: paramParsed.data.guildId },
      include: { tier: true },
    });
    const defaultTier = tiers.find((t) => t.isDefault) ?? null;
    const memberCountByTier = new Map<string, number>();
    for (const m of members) {
      if (m.role === 'OWNER') continue;
      const eff = resolveEffectiveMembership(m, defaultTier);
      if (eff.tierId) {
        memberCountByTier.set(eff.tierId, (memberCountByTier.get(eff.tierId) ?? 0) + 1);
      }
    }

    return {
      tiers: tiers.map((t) => ({
        id: t.id,
        name: t.name,
        description: t.description,
        color: t.color,
        position: t.position,
        isDefault: t.isDefault,
        permissions: sanitizePermissions(t.permissions),
        memberCount: memberCountByTier.get(t.id) ?? 0,
      })),
      availablePermissions: GUILD_PERMISSION_METADATA,
    };
  });

  fastify.post('/api/v1/guilds/:guildId/tiers', async (request, reply) => {
    const paramParsed = guildIdParamSchema.safeParse(request.params);
    if (!paramParsed.success) return reply.code(400).send({ error: 'Invalid guildId' });

    const bodyParsed = createTierSchema.safeParse(request.body);
    if (!bodyParsed.success) {
      return reply.code(400).send({ error: 'Validation Error', details: bodyParsed.error.flatten() });
    }

    const { guildId } = paramParsed.data;
    const access = await requireMembershipWithTier(guildId, request.user.id);
    if (!request.user.isAdmin && (!access || !hasGuildPermission(access.resolved, 'MANAGE_ROLES'))) {
      return reply.code(403).send({ error: 'Forbidden', message: 'MANAGE_ROLES permission required' });
    }

    const isOwnerOrServerAdmin = request.user.isAdmin || access?.member.role === 'OWNER';
    if (
      !isOwnerOrServerAdmin &&
      access &&
      bodyParsed.data.position >= access.resolved.effectivePosition
    ) {
      return reply.code(403).send({
        error: 'Forbidden',
        message: 'Cannot create a tier ranked equal to or higher than your own',
      });
    }

    await ensureDefaultGuildTiers(opts.prisma, guildId);
    const permissions = sanitizePermissions(bodyParsed.data.permissions);

    try {
      const created = await opts.prisma.$transaction(async (tx) => {
        if (bodyParsed.data.isDefault) {
          await tx.guildRoleTier.updateMany({
            where: { guildId, isDefault: true },
            data: { isDefault: false },
          });
        }
        const tier = await tx.guildRoleTier.create({
          data: {
            guildId,
            name: bodyParsed.data.name,
            description: bodyParsed.data.description ?? null,
            color: bodyParsed.data.color ?? '#14B8A6',
            position: bodyParsed.data.position,
            isDefault: bodyParsed.data.isDefault,
            permissions,
          },
        });
        await tx.guildEvent.create({
          data: {
            guildId,
            actorUserId: request.user.id,
            eventType: 'ROLE_TIER_CREATED',
            summary: `${request.user.username} created permission tier "${tier.name}".`,
            metadata: { tierId: tier.id },
          },
        });
        return tier;
      });

      return reply.code(201).send({
        id: created.id,
        name: created.name,
        description: created.description,
        color: created.color,
        position: created.position,
        isDefault: created.isDefault,
        permissions: sanitizePermissions(created.permissions),
        memberCount: 0,
      });
    } catch (err) {
      if (isUniqueConstraintError(err)) {
        return reply.code(409).send({
          error: 'Conflict',
          message: 'A permission tier with that name already exists',
        });
      }
      throw err;
    }
  });

  fastify.patch('/api/v1/guilds/:guildId/tiers/:tierId', async (request, reply) => {
    const paramParsed = tierParamSchema.safeParse(request.params);
    if (!paramParsed.success) return reply.code(400).send({ error: 'Invalid params' });

    const bodyParsed = updateTierSchema.safeParse(request.body);
    if (!bodyParsed.success) {
      return reply.code(400).send({ error: 'Validation Error', details: bodyParsed.error.flatten() });
    }

    const { guildId, tierId } = paramParsed.data;
    const access = await requireMembershipWithTier(guildId, request.user.id);
    if (!request.user.isAdmin && (!access || !hasGuildPermission(access.resolved, 'MANAGE_ROLES'))) {
      return reply.code(403).send({ error: 'Forbidden', message: 'MANAGE_ROLES permission required' });
    }

    const tier = await opts.prisma.guildRoleTier.findFirst({
      where: { id: tierId, guildId },
    });
    if (!tier) return reply.code(404).send({ error: 'Tier not found' });

    const isOwnerOrServerAdmin = request.user.isAdmin || access?.member.role === 'OWNER';
    if (!isOwnerOrServerAdmin && access) {
      if (tier.position >= access.resolved.effectivePosition) {
        return reply.code(403).send({
          error: 'Forbidden',
          message: 'Cannot edit a tier ranked equal to or higher than your own',
        });
      }
      if (
        bodyParsed.data.position !== undefined &&
        bodyParsed.data.position >= access.resolved.effectivePosition
      ) {
        return reply.code(403).send({
          error: 'Forbidden',
          message: 'Cannot move a tier to or above your own rank',
        });
      }
    }

    if (tier.isDefault && bodyParsed.data.isDefault === false) {
      return reply.code(400).send({
        error: 'Bad Request',
        message: 'Set another tier as default instead of unsetting the only default tier',
      });
    }

    const nextPermissions =
      bodyParsed.data.permissions !== undefined
        ? sanitizePermissions(bodyParsed.data.permissions)
        : undefined;

    try {
      const updated = await opts.prisma.$transaction(async (tx) => {
        if (bodyParsed.data.isDefault) {
          await tx.guildRoleTier.updateMany({
            where: { guildId, isDefault: true, id: { not: tierId } },
            data: { isDefault: false },
          });
        }
        const saved = await tx.guildRoleTier.update({
          where: { id: tierId },
          data: {
            ...(bodyParsed.data.name !== undefined ? { name: bodyParsed.data.name } : {}),
            ...(bodyParsed.data.description !== undefined
              ? { description: bodyParsed.data.description }
              : {}),
            ...(bodyParsed.data.color !== undefined ? { color: bodyParsed.data.color } : {}),
            ...(bodyParsed.data.position !== undefined ? { position: bodyParsed.data.position } : {}),
            ...(bodyParsed.data.isDefault !== undefined ? { isDefault: bodyParsed.data.isDefault } : {}),
            ...(nextPermissions !== undefined ? { permissions: nextPermissions } : {}),
          },
        });
        if (nextPermissions !== undefined) {
          await tx.guildMember.updateMany({
            where: { guildId, tierId, role: { not: 'OWNER' } },
            data: { role: deriveLegacyRoleFromPermissions(nextPermissions) },
          });
        }
        return saved;
      });

      await invalidateGuildLeaderboardCache(opts.redis, guildId);
      const memberCount = await opts.prisma.guildMember.count({
        where: { guildId, tierId },
      });

      return {
        id: updated.id,
        name: updated.name,
        description: updated.description,
        color: updated.color,
        position: updated.position,
        isDefault: updated.isDefault,
        permissions: sanitizePermissions(updated.permissions),
        memberCount,
      };
    } catch (err) {
      if (isUniqueConstraintError(err)) {
        return reply.code(409).send({
          error: 'Conflict',
          message: 'A permission tier with that name already exists',
        });
      }
      throw err;
    }
  });

  fastify.delete('/api/v1/guilds/:guildId/tiers/:tierId', async (request, reply) => {
    const paramParsed = tierParamSchema.safeParse(request.params);
    if (!paramParsed.success) return reply.code(400).send({ error: 'Invalid params' });

    const { guildId, tierId } = paramParsed.data;
    const access = await requireMembershipWithTier(guildId, request.user.id);
    if (!request.user.isAdmin && (!access || !hasGuildPermission(access.resolved, 'MANAGE_ROLES'))) {
      return reply.code(403).send({ error: 'Forbidden', message: 'MANAGE_ROLES permission required' });
    }

    const tier = await opts.prisma.guildRoleTier.findFirst({
      where: { id: tierId, guildId },
    });
    if (!tier) return reply.code(404).send({ error: 'Tier not found' });

    const isOwnerOrServerAdmin = request.user.isAdmin || access?.member.role === 'OWNER';
    if (!isOwnerOrServerAdmin && access && tier.position >= access.resolved.effectivePosition) {
      return reply.code(403).send({
        error: 'Forbidden',
        message: 'Cannot delete a tier ranked equal to or higher than your own',
      });
    }

    if (tier.isDefault) {
      return reply.code(400).send({
        error: 'Bad Request',
        message: 'Set another tier as default before deleting this tier',
      });
    }

    const defaultTier = await opts.prisma.guildRoleTier.findFirst({
      where: { guildId, isDefault: true, id: { not: tierId } },
    });

    await opts.prisma.$transaction(async (tx) => {
      await tx.guildMember.updateMany({
        where: { guildId, tierId, role: { not: 'OWNER' } },
        data: {
          tierId: defaultTier?.id ?? null,
          role: 'MEMBER',
        },
      });
      await tx.guildRoleTier.delete({ where: { id: tierId } });
      await tx.guildEvent.create({
        data: {
          guildId,
          actorUserId: request.user.id,
          eventType: 'ROLE_TIER_DELETED',
          summary: `${request.user.username} deleted permission tier "${tier.name}".`,
        },
      });
    });

    await invalidateGuildLeaderboardCache(opts.redis, guildId);
    return { deleted: true, id: tierId };
  });

  fastify.patch('/api/v1/guilds/:guildId/members/:userId', async (request, reply) => {
    const paramParsed = memberParamSchema.safeParse(request.params);
    if (!paramParsed.success) return reply.code(400).send({ error: 'Invalid params' });

    const bodyParsed = roleUpdateSchema.safeParse(request.body);
    if (!bodyParsed.success) {
      return reply.code(400).send({ error: 'Validation Error', details: bodyParsed.error.flatten() });
    }

    const { guildId, userId } = paramParsed.data;
    const actorAccess = await requireMembershipWithTier(guildId, request.user.id);
    if (!request.user.isAdmin && (!actorAccess || !hasGuildPermission(actorAccess.resolved, 'MANAGE_ROLES'))) {
      return reply.code(403).send({ error: 'Forbidden', message: 'MANAGE_ROLES permission required' });
    }

    const targetAccess = await requireMembershipWithTier(guildId, userId);
    if (!targetAccess) return reply.code(404).send({ error: 'Member not found' });

    if (targetAccess.member.role === 'OWNER') {
      return reply.code(400).send({ error: 'Bad Request', message: 'Cannot change OWNER role' });
    }

    if (
      actorAccess &&
      !canActorModifyTarget(
        actorAccess.resolved,
        targetAccess.resolved,
        actorAccess.member.role,
        targetAccess.member.role,
        request.user.isAdmin,
      )
    ) {
      return reply.code(403).send({
        error: 'Forbidden',
        message: 'Cannot change the role of a member ranked equal to or higher than you',
      });
    }

    const tiers = await ensureDefaultGuildTiers(opts.prisma, guildId);
    let nextTierId: string | null = targetAccess.member.tierId;
    let nextTierName: string = targetAccess.resolved.tierName;
    let nextTierColor: string | null = targetAccess.resolved.tierColor;
    let nextRole: GuildRole = targetAccess.member.role;

    if (bodyParsed.data.tierId) {
      const targetTier = tiers.find((t) => t.id === bodyParsed.data.tierId);
      if (!targetTier) {
        return reply.code(404).send({ error: 'Not Found', message: 'Permission tier not found' });
      }
      const isOwnerOrServerAdmin = request.user.isAdmin || actorAccess?.member.role === 'OWNER';
      if (
        !isOwnerOrServerAdmin &&
        actorAccess &&
        targetTier.position >= actorAccess.resolved.effectivePosition
      ) {
        return reply.code(403).send({
          error: 'Forbidden',
          message: 'Cannot assign a tier ranked equal to or higher than your own',
        });
      }
      const perms = sanitizePermissions(targetTier.permissions);
      nextTierId = targetTier.id;
      nextTierName = targetTier.name;
      nextTierColor = targetTier.color;
      nextRole = deriveLegacyRoleFromPermissions(perms);
    } else if (bodyParsed.data.role) {
      nextRole = bodyParsed.data.role as GuildRole;
      const matchedTier =
        nextRole === 'ADMIN'
          ? tiers.find((t) => t.name.toLowerCase() === 'admin') ??
            tiers.find((t) => sanitizePermissions(t.permissions).includes('MANAGE_ROLES')) ??
            null
          : tiers.find((t) => t.isDefault) ?? null;
      nextTierId = matchedTier?.id ?? null;
      nextTierName = matchedTier?.name ?? (nextRole === 'ADMIN' ? 'Admin' : 'Member');
      nextTierColor = matchedTier?.color ?? null;
    }

    await opts.prisma.guildMember.update({
      where: {
        guildId_userId: {
          guildId,
          userId,
        },
      },
      data: {
        role: nextRole,
        tierId: nextTierId,
      },
    });
    await invalidateGuildLeaderboardCache(opts.redis, guildId);

    return {
      userId,
      role: nextRole,
      tierId: nextTierId,
      tierName: nextTierName,
      tierColor: nextTierColor,
    };
  });

  fastify.delete('/api/v1/guilds/:guildId/members/:userId', async (request, reply) => {
    const paramParsed = memberParamSchema.safeParse(request.params);
    if (!paramParsed.success) return reply.code(400).send({ error: 'Invalid params' });

    const { guildId, userId } = paramParsed.data;
    const actorAccess = await requireMembershipWithTier(guildId, request.user.id);
    if (!actorAccess && !request.user.isAdmin) {
      return reply.code(403).send({ error: 'Forbidden' });
    }

    const targetAccess = await requireMembershipWithTier(guildId, userId);
    if (!targetAccess) return reply.code(404).send({ error: 'Member not found' });

    if (targetAccess.member.role === 'OWNER') {
      return reply.code(400).send({ error: 'Bad Request', message: 'Guild OWNER cannot be removed' });
    }

    const isSelf = userId === request.user.id;
    const canKick =
      request.user.isAdmin ||
      (actorAccess != null &&
        hasGuildPermission(actorAccess.resolved, 'KICK_MEMBERS') &&
        canActorModifyTarget(
          actorAccess.resolved,
          targetAccess.resolved,
          actorAccess.member.role,
          targetAccess.member.role,
          request.user.isAdmin,
        ));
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

    const access = await requireMembershipWithTier(guildId, request.user.id);
    if (!access) return reply.code(403).send({ error: 'Forbidden' });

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

    const defaultTier = await opts.prisma.guildRoleTier.findFirst({
      where: { guildId, isDefault: true },
    });
    const members = await opts.prisma.guildMember.findMany({
      where: { guildId },
      include: {
        tier: true,
        user: {
          select: {
            id: true,
            username: true,
            displayName: true,
            avatarUrl: true,
            totalXp: true,
            level: true,
            currentStreak: true,
            lastActivityDate: true,
            timezone: true,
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
        const eff = resolveEffectiveMembership(m, defaultTier);
        const score =
          scope === 'all_time'
            ? m.user.totalXp
            : scope === 'monthly'
              ? (monthlyXpByUser.get(m.userId) ?? 0)
              : liveStreak(m.user);
        return {
          userId: m.userId,
          username: m.user.username,
          displayName: m.user.displayName,
          avatarUrl: m.user.avatarUrl,
          role: m.role,
          tierName: eff.tierName,
          tierColor: eff.tierColor,
          level: m.user.level,
          totalXp: m.user.totalXp,
          currentStreak: liveStreak(m.user),
          score,
        };
      })
      .sort((a, b) => b.score - a.score || a.username.localeCompare(b.username))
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

    const access = await requireMembershipWithTier(paramParsed.data.guildId, request.user.id);
    if (!access) return reply.code(403).send({ error: 'Forbidden' });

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
