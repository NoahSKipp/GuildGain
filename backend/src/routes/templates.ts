import {
  MetricType,
  Prisma,
  SportCategory,
  WinCondition,
  type PrismaClient,
} from '@prisma/client';
import type { FastifyPluginAsync } from 'fastify';
import { z } from 'zod';
import { blankOrNullToNull } from '../lib/zod-helpers.js';
import {
  getMemberEffectivePermissions,
  hasGuildPermission,
} from '../services/guild-permissions.js';
import {
  competitionRulesConfigSchema,
  parseRulesConfig,
} from '../services/rules-engine.js';

/** A template is anyone's to use, so it says nothing of where its author was. */
function zoneless(raw: unknown) {
  const rules = parseRulesConfig(raw);
  return rules && { ...rules, timezone: undefined };
}

export interface TemplateRoutesOptions {
  prisma: PrismaClient;
}

const listTemplatesQuerySchema = z.object({
  guildId: z.string().uuid().optional(),
  sportCategory: z.nativeEnum(SportCategory).optional(),
});

const createTemplateSchema = z.object({
  guildId: blankOrNullToNull(z.string().uuid()),
  name: z.string().trim().min(2).max(80),
  description: blankOrNullToNull(z.string().trim().max(280)),
  sportCategory: z.nativeEnum(SportCategory),
  metricType: z.nativeEnum(MetricType),
  winCondition: z.nativeEnum(WinCondition),
  defaultTargetValue: z.number().positive().nullable().optional(),
  defaultDurationHours: z.number().int().min(1).max(24 * 366),
  unitLabel: blankOrNullToNull(z.string().trim().max(32)),
  rulesConfig: competitionRulesConfigSchema.nullable().optional(),
});

const templateParamSchema = z.object({ templateId: z.string().uuid() });

export const templateRoutes: FastifyPluginAsync<TemplateRoutesOptions> = async (fastify, opts) => {
  fastify.addHook('preHandler', fastify.authenticate);

  fastify.get('/api/v1/templates', async (request, reply) => {
    const parsed = listTemplatesQuerySchema.safeParse(request.query);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'Validation Error', details: parsed.error.flatten() });
    }

    const userGuilds = await opts.prisma.guildMember.findMany({
      where: { userId: request.user.id },
      select: { guildId: true },
    });
    const guildIds = userGuilds.map((g) => g.guildId);

    const templates = await opts.prisma.competitionTemplate.findMany({
      where: {
        ...(parsed.data.sportCategory ? { sportCategory: parsed.data.sportCategory } : {}),
        OR: [
          { isSystemPreset: true },
          { creatorId: request.user.id },
          ...(parsed.data.guildId && guildIds.includes(parsed.data.guildId)
            ? [{ guildId: parsed.data.guildId }]
            : guildIds.length > 0
              ? [{ guildId: { in: guildIds } }]
              : []),
        ],
      },
      orderBy: [{ isSystemPreset: 'desc' }, { createdAt: 'desc' }],
    });

    return {
      templates: templates.map((t) => ({
        id: t.id,
        creatorId: t.creatorId,
        guildId: t.guildId,
        isSystemPreset: t.isSystemPreset,
        name: t.name,
        description: t.description,
        sportCategory: t.sportCategory,
        metricType: t.metricType,
        winCondition: t.winCondition,
        defaultTargetValue: t.defaultTargetValue,
        defaultDurationHours: t.defaultDurationHours,
        unitLabel: t.unitLabel ?? null,
        rulesConfig: zoneless(t.rulesConfig),
        createdAt: t.createdAt.toISOString(),
      })),
    };
  });

  fastify.post('/api/v1/templates', async (request, reply) => {
    const parsed = createTemplateSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'Validation Error', details: parsed.error.flatten() });
    }

    if (parsed.data.guildId) {
      const access = await getMemberEffectivePermissions(
        opts.prisma,
        parsed.data.guildId,
        request.user.id,
      );
      if (!access) {
        return reply.code(403).send({ error: 'Forbidden', message: 'Not a member of specified guild' });
      }
      if (!request.user.isAdmin && !hasGuildPermission(access.resolved, 'CREATE_COMPETITIONS')) {
        return reply.code(403).send({
          error: 'Forbidden',
          message: 'Your guild role does not allow creating guild templates',
        });
      }
    }

    const template = await opts.prisma.competitionTemplate.create({
      data: {
        creatorId: request.user.id,
        guildId: parsed.data.guildId ?? null,
        isSystemPreset: false,
        name: parsed.data.name,
        description: parsed.data.description ?? null,
        sportCategory: parsed.data.sportCategory,
        metricType: parsed.data.metricType,
        winCondition: parsed.data.winCondition,
        defaultTargetValue: parsed.data.defaultTargetValue ?? null,
        defaultDurationHours: parsed.data.defaultDurationHours,
        unitLabel: parsed.data.unitLabel ?? parsed.data.rulesConfig?.unitLabel ?? null,
        rulesConfig: parsed.data.rulesConfig
          ? (parsed.data.rulesConfig as Prisma.InputJsonValue)
          : Prisma.DbNull,
      },
    });

    return reply.code(201).send({
      id: template.id,
      creatorId: template.creatorId,
      guildId: template.guildId,
      isSystemPreset: template.isSystemPreset,
      name: template.name,
      description: template.description,
      sportCategory: template.sportCategory,
      metricType: template.metricType,
      winCondition: template.winCondition,
      defaultTargetValue: template.defaultTargetValue,
      defaultDurationHours: template.defaultDurationHours,
      unitLabel: template.unitLabel ?? null,
      rulesConfig: zoneless(template.rulesConfig),
      createdAt: template.createdAt.toISOString(),
    });
  });

  fastify.delete('/api/v1/templates/:templateId', async (request, reply) => {
    const parsed = templateParamSchema.safeParse(request.params);
    if (!parsed.success) return reply.code(400).send({ error: 'Invalid templateId' });

    const template = await opts.prisma.competitionTemplate.findUnique({
      where: { id: parsed.data.templateId },
    });
    if (!template) return reply.code(404).send({ error: 'Not Found' });
    if (template.isSystemPreset) {
      return reply.code(403).send({ error: 'Forbidden', message: 'System presets cannot be deleted' });
    }
    if (template.creatorId !== request.user.id) {
      return reply.code(403).send({ error: 'Forbidden', message: 'Only template creator can delete' });
    }

    await opts.prisma.competitionTemplate.delete({ where: { id: template.id } });
    return { deleted: true };
  });
};
