import {
  CompetitionStatus,
  ProgressPhotoPolicy,
  StakeType,
  MetricType,
  Prisma,
  SportCategory,
  WinCondition,
  type PrismaClient,
} from '@prisma/client';
import type { FastifyPluginAsync } from 'fastify';
import type { Redis } from 'ioredis';
import { z } from 'zod';
import {
  blankOrNullToNull,
  blankOrNullToUndefined,
  nullToUndefined,
} from '../lib/zod-helpers.js';
import {
  getCurrentPeriodForUser,
  loadRuleLogs,
  previewCompetitionXp,
  recalculateParticipantProgress,
  refreshActiveCompetitionRulesIfNeeded,
  type CompetitionSchedulerHooks,
} from '../services/competition-service.js';
import { computeCompetitionAnalytics } from '../services/competition-analytics.js';
import {
  getMemberEffectivePermissions,
  hasGuildPermission,
} from '../services/guild-permissions.js';
import {
  competitionRulesConfigSchema,
  keepWallClock,
  parseRulesConfig,
  previewCompetitionSchedule,
} from '../services/rules-engine.js';
import { preserveDailyPosts } from '../services/daily-post-service.js';
import { computeMoneySettlement, winnerIds } from '../services/stakes.js';
import {
  actOnTiebreaker,
  ruleSchema,
  tiebreakerView,
} from '../services/tiebreaker-service.js';
import { createNotification } from '../services/stakes.js';
import { getPhotoStatus } from '../services/photo-policy.js';
import {
  calculateXpPool,
  compareParticipantsForCondition,
  sharedRanks,
} from '../services/xp-engine.js';
import { calendarsOf, clockFor, isPersonal, logsUntil, missedBeforeJoining, personalDates, refreshBounds, viewedBy } from '../services/calendar-service.js';

export interface CompetitionRoutesOptions {
  prisma: PrismaClient;
  redis?: Redis | null;
  schedulerHooks?: CompetitionSchedulerHooks;
}

const listCompetitionsQuerySchema = z.object({
  status: z.nativeEnum(CompetitionStatus).optional(),
  guildId: z.string().uuid().optional(),
});

const createCompetitionSchema = z.object({
  templateId: blankOrNullToNull(z.string().uuid()),
  guildId: blankOrNullToNull(z.string().uuid()),
  name: z.string().trim().min(2).max(80),
  description: blankOrNullToNull(z.string().trim().max(300)),
  sportCategory: z.nativeEnum(SportCategory),
  metricType: z.nativeEnum(MetricType),
  winCondition: z.nativeEnum(WinCondition),
  targetValue: z.number().positive().nullable().optional(),
  unitLabel: blankOrNullToNull(z.string().trim().max(32)),
  rulesConfig: competitionRulesConfigSchema.nullable().optional(),
  startTime: blankOrNullToUndefined(z.string().datetime()),
  endTime: blankOrNullToUndefined(z.string().datetime()),
  durationHours: nullToUndefined(z.number().int().min(1).max(24 * 366).optional()),
  invitedUserIds: nullToUndefined(z.array(z.string().uuid()).max(50).optional()),
  saveAsTemplate: nullToUndefined(z.boolean().default(false)),
  photoPolicy: nullToUndefined(z.nativeEnum(ProgressPhotoPolicy).default('NONE')),
  stakeType: nullToUndefined(z.nativeEnum(StakeType).default('XP_ONLY')),
  prizeText: blankOrNullToNull(z.string().trim().max(200)),
  penaltyText: blankOrNullToNull(z.string().trim().max(200)),
  stakeAmount: z.number().positive().max(100000).nullable().optional(),
  stakeCurrency: blankOrNullToNull(z.string().trim().min(1).max(8)),
  tiebreakerEnabled: nullToUndefined(z.boolean().default(false)),
});

const joinBodySchema = z
  .object({ acceptStake: nullToUndefined(z.boolean().optional()) })
  .nullish();

const previewXpSchema = z.object({
  sportCategory: z.nativeEnum(SportCategory),
  metricType: z.nativeEnum(MetricType),
  winCondition: z.nativeEnum(WinCondition),
  targetValue: z.number().positive().nullable().optional(),
  durationHours: z.number().min(0),
  activeParticipants: z.number().int().min(1),
  averageWinningOutput: z.number().min(0).nullable().optional(),
  startTime: blankOrNullToUndefined(z.string().datetime()),
  endTime: blankOrNullToUndefined(z.string().datetime()),
  unitLabel: blankOrNullToNull(z.string().trim().max(32)),
  rulesConfig: competitionRulesConfigSchema.nullable().optional(),
});

/** The fields of a viewed challenge as the API sends them. */
const timesAndRules = (seen: ReturnType<typeof viewedBy>) => ({
  personalDays: seen.personalDays,
  rulesConfig: seen.rulesConfig,
  startTime: seen.startTime.toISOString(),
  endTime: seen.endTime.toISOString(),
});

const competitionParamSchema = z.object({ competitionId: z.string().uuid() });

export const competitionRoutes: FastifyPluginAsync<CompetitionRoutesOptions> = async (
  fastify,
  opts,
) => {
  fastify.addHook('preHandler', fastify.authenticate);

  fastify.post('/api/v1/competitions/preview-xp', async (request, reply) => {
    const parsed = previewXpSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'Validation Error', details: parsed.error.flatten() });
    }
    return previewCompetitionXp({ ...parsed.data, userTimezone: request.user.timezone });
  });

  fastify.get('/api/v1/competitions', async (request, reply) => {
    const parsed = listCompetitionsQuerySchema.safeParse(request.query);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'Validation Error', details: parsed.error.flatten() });
    }

    const userGuilds = await opts.prisma.guildMember.findMany({
      where: { userId: request.user.id },
      select: { guildId: true },
    });
    const guildIds = userGuilds.map((g) => g.guildId);

    const competitions = await opts.prisma.competition.findMany({
      where: {
        ...(parsed.data.status ? { status: parsed.data.status } : {}),
        ...(parsed.data.guildId ? { guildId: parsed.data.guildId } : {}),
        OR: [
          { creatorId: request.user.id },
          { participants: { some: { userId: request.user.id } } },
          ...(guildIds.length > 0 ? [{ guildId: { in: guildIds } }] : []),
        ],
      },
      include: {
        guild: { select: { id: true, name: true } },
        tiebreaker: { select: { phase: true } },
        participants: {
          include: {
            user: {
              select: { id: true, displayName: true, username: true, avatarUrl: true, timezone: true },
            },
          },
        },
      },
      orderBy: [{ startTime: 'desc' }],
    });

    const logs = await loadRuleLogs(opts.prisma, competitions, request.user.id);

    const summaries = await Promise.all(
      competitions.map(async (c) => {
        await refreshActiveCompetitionRulesIfNeeded(opts.prisma, c, logs);
        const myEntry = c.participants.find((p) => p.userId === request.user.id);
        const sortedLive = [...c.participants].sort((a, b) =>
          compareParticipantsForCondition(a, b, c.winCondition),
        );
        const liveRank = myEntry
          ? myEntry.finalRank ??
            sharedRanks(sortedLive, c.winCondition)[sortedLive.findIndex((p) => p.userId === request.user.id)]!
          : null;
        const leaderValue = sortedLive[0]?.currentValue ?? 0;
        const currentPeriod = await getCurrentPeriodForUser(
          opts.prisma,
          c,
          myEntry ? request.user.id : null,
          undefined,
          logs,
        );

        return {
          id: c.id,
          templateId: c.templateId,
          guildId: c.guildId,
          guildName: c.guild?.name ?? null,
          creatorId: c.creatorId,
          name: c.name,
          description: c.description,
          sportCategory: c.sportCategory,
          metricType: c.metricType,
          winCondition: c.winCondition,
          targetValue: c.targetValue,
          unitLabel: c.unitLabel ?? null,
          currentPeriod,
          ...timesAndRules(viewedBy(c, request.user.timezone, Boolean(myEntry), c.creatorId === request.user.id)),
          status: c.status,
          calculatedXpPool: c.calculatedXpPool,
          photoPolicy: c.photoPolicy,
          stakeType: c.stakeType,
          prizeText: c.prizeText,
          penaltyText: c.penaltyText,
          stakeAmount: c.stakeAmount,
          stakeCurrency: c.stakeCurrency,
          winnerUserId: c.winnerUserId,
          tiebreakerPhase: c.tiebreaker?.phase ?? null,
          participantCount: c.participants.length,
          joined: Boolean(myEntry),
          myCurrentValue: myEntry?.currentValue ?? 0,
          myCompletedPeriods: myEntry?.completedPeriods ?? 0,
          myMissedPeriods: myEntry?.missedPeriods ?? 0,
          myIsEliminated: myEntry?.isEliminated ?? false,
          myRank: liveRank,
          myXpAwarded: myEntry?.xpAwarded ?? 0,
          leaderValue,
          createdAt: c.createdAt.toISOString(),
        };
      }),
    );

    return { competitions: summaries };
  });

  fastify.post('/api/v1/competitions', async (request, reply) => {
    const parsed = createCompetitionSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'Validation Error', details: parsed.error.flatten() });
    }

    const data = parsed.data;
    const now = new Date();
    const startTime = data.startTime ? new Date(data.startTime) : now;
    const durationHours = data.durationHours ?? 168;
    const endTime = data.endTime
      ? new Date(data.endTime)
      : new Date(startTime.getTime() + durationHours * 3_600_000);

    if (endTime <= startTime) {
      return reply.code(400).send({ error: 'Validation Error', message: 'endTime must be after startTime' });
    }

    const stakeType = data.stakeType ?? 'XP_ONLY';
    if (stakeType === 'MONEY' && (!data.stakeAmount || data.stakeAmount <= 0)) {
      return reply.code(400).send({
        error: 'Validation Error',
        message: 'Money challenges need a stakeAmount greater than zero.',
      });
    }
    if (stakeType === 'CUSTOM' && !data.prizeText && !data.penaltyText) {
      return reply.code(400).send({
        error: 'Validation Error',
        message: 'Custom challenges need a prize and/or a penalty.',
      });
    }

    const rulesConfig = data.rulesConfig ?? null;
    const unitLabel = data.unitLabel?.trim() || rulesConfig?.unitLabel?.trim() || null;

    if (
      (data.winCondition === 'DAILY_QUOTA_STREAK' || data.winCondition === 'LAST_STANDING') &&
      (!rulesConfig || rulesConfig.cadence === 'NONE' || !rulesConfig.progression)
    ) {
      return reply.code(400).send({
        error: 'Validation Error',
        message: 'DAILY_QUOTA_STREAK and LAST_STANDING require rulesConfig with cadence and progression.',
      });
    }

    if (
      data.winCondition === 'MULTI_METRIC_POINTS' &&
      (!rulesConfig?.metricWeights || rulesConfig.metricWeights.length === 0)
    ) {
      return reply.code(400).send({
        error: 'Validation Error',
        message: 'MULTI_METRIC_POINTS requires rulesConfig.metricWeights.',
      });
    }

    // With no zone from anywhere, dates could be a day off, so the challenge keeps the shared clock.
    const zone = rulesConfig?.timezone || request.user.timezone;
    const dates = zone ? personalDates(data.winCondition, startTime, endTime, zone) : null;

    const schedulePreview = previewCompetitionSchedule({
      dates,
      startTime,
      endTime,
      metricType: data.metricType,
      winCondition: data.winCondition,
      targetValue: data.targetValue ?? null,
      unitLabel,
      rulesConfig,
    });

    const resolvedTargetValue =
      data.targetValue && data.targetValue > 0
        ? data.targetValue
        : schedulePreview.totalPeriods > 0 && schedulePreview.cumulativeTarget > 0
          ? schedulePreview.cumulativeTarget
          : null;

    if (
      (data.winCondition === 'FIRST_TO_GOAL' || data.winCondition === 'GOAL_COMPLETION') &&
      (!resolvedTargetValue || resolvedTargetValue <= 0)
    ) {
      return reply.code(400).send({
        error: 'Validation Error',
        message: 'targetValue is required for FIRST_TO_GOAL and GOAL_COMPLETION competitions',
      });
    }

    if (data.guildId) {
      const access = await getMemberEffectivePermissions(
        opts.prisma,
        data.guildId,
        request.user.id,
      );
      if (!access) {
        return reply.code(403).send({ error: 'Forbidden', message: 'Not a member of specified guild' });
      }
      if (!request.user.isAdmin && !hasGuildPermission(access.resolved, 'CREATE_COMPETITIONS')) {
        return reply.code(403).send({
          error: 'Forbidden',
          message: 'Your guild role does not allow creating challenges',
        });
      }
    }

    const initialStatus: CompetitionStatus =
      startTime.getTime() <= now.getTime() ? 'ACTIVE' : 'UPCOMING';

    const participantIds = new Set<string>([request.user.id]);
    for (const id of data.invitedUserIds ?? []) {
      participantIds.add(id);
    }

    const computedDurationHours = (endTime.getTime() - startTime.getTime()) / 3_600_000;
    const estPool = calculateXpPool({
      sportCategory: data.sportCategory,
      metricType: data.metricType,
      winCondition: data.winCondition,
      targetValue: resolvedTargetValue,
      durationHours: computedDurationHours,
      activeParticipants: Math.max(2, participantIds.size),
    });

    const jsonRules = rulesConfig ? (rulesConfig as Prisma.InputJsonValue) : Prisma.DbNull;

    const created = await opts.prisma.$transaction(async (tx) => {
      let templateId = data.templateId ?? null;
      if (data.saveAsTemplate) {
        const savedTemplate = await tx.competitionTemplate.create({
          data: {
            creatorId: request.user.id,
            guildId: data.guildId ?? null,
            isSystemPreset: false,
            name: data.name,
            description: data.description ?? null,
            sportCategory: data.sportCategory,
            metricType: data.metricType,
            winCondition: data.winCondition,
            defaultTargetValue: resolvedTargetValue,
            defaultDurationHours: Math.max(1, Math.round(computedDurationHours)),
            unitLabel,
            rulesConfig: rulesConfig ? ({ ...rulesConfig, timezone: undefined } as Prisma.InputJsonValue) : Prisma.DbNull,
          },
        });
        templateId = savedTemplate.id;
      }

      const competition = await tx.competition.create({
        data: {
          templateId,
          guildId: data.guildId ?? null,
          creatorId: request.user.id,
          name: data.name,
          description: data.description ?? null,
          sportCategory: data.sportCategory,
          metricType: data.metricType,
          winCondition: data.winCondition,
          targetValue: resolvedTargetValue,
          unitLabel,
          rulesConfig: jsonRules,
          startTime,
          endTime,
          startDate: dates?.startDate ?? null,
          endDate: dates?.endDate ?? null,
          status: initialStatus,
          calculatedXpPool: estPool.poolXp,
          photoPolicy: data.photoPolicy ?? 'NONE',
          stakeType,
          prizeText: stakeType === 'XP_ONLY' ? null : (data.prizeText ?? null),
          penaltyText: stakeType === 'XP_ONLY' ? null : (data.penaltyText ?? null),
          stakeAmount: stakeType === 'MONEY' ? (data.stakeAmount ?? null) : null,
          stakeCurrency: stakeType === 'MONEY' ? (data.stakeCurrency ?? 'EUR') : null,
          tiebreakerEnabled: data.tiebreakerEnabled ?? false,
        },
      });

      const validUsers = await tx.user.findMany({
        where: { id: { in: [...participantIds] } },
        select: { id: true, timezone: true },
      });

      for (const u of validUsers) {
        await tx.competitionParticipant.create({
          data: {
            competitionId: competition.id,
            userId: u.id,
            stakeAcceptedAt: u.id === request.user.id && stakeType !== 'XP_ONLY' ? now : null,
            // Dates over before the challenge even began; one deliberately backdated keeps its past.
            skippedDates: missedBeforeJoining(competition, u.timezone, startTime < now ? startTime : now),
          },
        });
      }

      if (data.guildId) {
        await tx.guildEvent.create({
          data: {
            guildId: data.guildId,
            actorUserId: request.user.id,
            eventType: 'COMPETITION_CREATED',
            summary: `${request.user.username} started "${competition.name}".`,
            metadata: { competitionId: competition.id },
          },
        });
      }

      return { competition, participantCount: validUsers.length };
    });

    await refreshBounds(opts.prisma, created.competition.id);
    created.competition = await opts.prisma.competition.findUniqueOrThrow({
      where: { id: created.competition.id },
    });

    if (opts.schedulerHooks?.scheduleLifecycle) {
      await opts.schedulerHooks.scheduleLifecycle(
        created.competition.id,
        created.competition.startTime,
        created.competition.endTime,
      );
    }

    return reply.code(201).send({
      id: created.competition.id,
      templateId: created.competition.templateId,
      guildId: created.competition.guildId,
      creatorId: created.competition.creatorId,
      name: created.competition.name,
      description: created.competition.description,
      sportCategory: created.competition.sportCategory,
      metricType: created.competition.metricType,
      winCondition: created.competition.winCondition,
      targetValue: created.competition.targetValue,
      unitLabel: created.competition.unitLabel,
      ...timesAndRules(viewedBy(created.competition, request.user.timezone, true, true)),
      status: created.competition.status,
      calculatedXpPool: created.competition.calculatedXpPool,
      photoPolicy: created.competition.photoPolicy,
      stakeType: created.competition.stakeType,
      prizeText: created.competition.prizeText,
      penaltyText: created.competition.penaltyText,
      stakeAmount: created.competition.stakeAmount,
      stakeCurrency: created.competition.stakeCurrency,
      tiebreakerEnabled: created.competition.tiebreakerEnabled,
      participantCount: created.participantCount,
      joined: true,
    });
  });

  fastify.get('/api/v1/competitions/:competitionId', async (request, reply) => {
    const parsed = competitionParamSchema.safeParse(request.params);
    if (!parsed.success) return reply.code(400).send({ error: 'Invalid competitionId' });

    const competition = await opts.prisma.competition.findUnique({
      where: { id: parsed.data.competitionId },
      include: {
        guild: { select: { id: true, name: true } },
        tiebreaker: { include: { options: true, votes: true } },
        participants: {
          include: {
            user: {
              select: {
                id: true,
                username: true,
                displayName: true,
                avatarUrl: true, timezone: true,
                level: true,
              },
            },
          },
        },
      },
    });

    if (!competition) return reply.code(404).send({ error: 'Not Found' });

    const isParticipant = competition.participants.some((p) => p.userId === request.user.id);
    if (!isParticipant && competition.guildId) {
      const member = await opts.prisma.guildMember.findUnique({
        where: { guildId_userId: { guildId: competition.guildId, userId: request.user.id } },
      });
      if (!member) {
        return reply.code(403).send({ error: 'Forbidden' });
      }
    }

    const participantIds = competition.participants.map((p) => p.userId);
    const analyticsLogs =
      participantIds.length > 0
        ? await opts.prisma.activityLog.findMany({
            where: {
              userId: { in: participantIds },
              recordedAt: { gte: competition.startTime, lte: logsUntil(competition) },
              OR: [{ competitionId: null }, { competitionId: competition.id }],
            },
            select: {
              id: true,
              userId: true,
              metricType: true,
              value: true,
              source: true,
              metadata: true,
              recordedAt: true,
              localDate: true,
              competitionId: true,
            },
          })
        : [];

    await refreshActiveCompetitionRulesIfNeeded(opts.prisma, competition, analyticsLogs);

    const sorted = [...competition.participants].sort((a, b) => {
      if (a.finalRank != null && b.finalRank != null) return a.finalRank - b.finalRank;
      return compareParticipantsForCondition(a, b, competition.winCondition);
    });

    const participantCount = sorted.length;
    const payoutRule = participantCount >= 4 ? 'TOP_HEAVY_75_25' : 'WINNER_TAKES_ALL_100';
    const firstPlaceXp =
      competition.calculatedXpPool <= 0
        ? 0
        : participantCount >= 4
          ? Math.round(competition.calculatedXpPool * 0.75)
          : competition.calculatedXpPool;
    const secondPlaceXp =
      competition.calculatedXpPool <= 0 || participantCount < 4
        ? 0
        : competition.calculatedXpPool - firstPlaceXp;

    const seen = viewedBy(competition, request.user.timezone, isParticipant, competition.creatorId === request.user.id);
    const rulesConfig = seen.rulesConfig;
    const currentPeriod = await getCurrentPeriodForUser(
      opts.prisma,
      competition,
      isParticipant ? request.user.id : null,
      undefined,
      analyticsLogs,
    );
    const schedulePreview = previewCompetitionSchedule({
      startTime: seen.startTime,
      endTime: seen.endTime,
      dates: competition.startDate && competition.endDate
        ? { startDate: competition.startDate, endDate: competition.endDate }
        : null,
      metricType: competition.metricType,
      winCondition: competition.winCondition,
      targetValue: competition.targetValue,
      unitLabel: competition.unitLabel,
      rulesConfig,
    });

    const liveRanks = sharedRanks(sorted, competition.winCondition);
    const participantDtos = sorted.map((p, index) => ({
      userId: p.userId,
      username: p.user.username,
      displayName: p.user.displayName,
      avatarUrl: p.user.avatarUrl,
      level: p.user.level,
      currentValue: p.currentValue,
      completedPeriods: p.completedPeriods,
      missedPeriods: p.missedPeriods,
      isEliminated: p.isEliminated,
      rank: p.finalRank ?? liveRanks[index]!,
      xpAwarded: p.xpAwarded,
      goalCompletedAt: p.goalCompletedAt?.toISOString() ?? null,
      joinedAt: p.joinedAt.toISOString(),
      stakeAccepted: Boolean(p.stakeAcceptedAt),
      ...clockFor(competition, p, p.user.timezone),
    }));

    const analytics = computeCompetitionAnalytics({
      calendars: await calendarsOf(opts.prisma, competition),
      competition: {
        id: competition.id,
        metricType: competition.metricType,
        winCondition: competition.winCondition,
        targetValue: competition.targetValue,
        unitLabel: competition.unitLabel ?? null,
        startTime: seen.startTime,
        endTime: seen.endTime,
        status: competition.status,
        rulesConfig: competition.rulesConfig,
      },
      participants: participantDtos,
      logs: analyticsLogs,
      viewerUserId: request.user.id,
      currentPeriod,
    });

    let canManage = competition.creatorId === request.user.id || request.user.isAdmin;
    if (!canManage && competition.guildId) {
      const access = await getMemberEffectivePermissions(
        opts.prisma,
        competition.guildId,
        request.user.id,
      );
      canManage = Boolean(access && hasGuildPermission(access.resolved, 'MANAGE_COMPETITIONS'));
    }

    const me = competition.participants.find((p) => p.userId === request.user.id);
    const photoStatus = isParticipant
      ? await getPhotoStatus(opts.prisma, competition, request.user.id)
      : null;
    const pendingSuggestionCount =
      competition.creatorId === request.user.id
        ? await opts.prisma.stakeSuggestion.count({
            where: { competitionId: competition.id, status: 'PENDING' },
          })
        : 0;
    const settlement =
      competition.status === 'COMPLETED'
        ? computeMoneySettlement({
            stakeType: competition.stakeType,
            stakeAmount: competition.stakeAmount,
            stakeCurrency: competition.stakeCurrency,
            winnerUserIds: winnerIds(competition),
            participants: competition.participants,
          })
        : [];

    return {
      photoPolicy: competition.photoPolicy,
      photoStatus,
      stakeType: competition.stakeType,
      prizeText: competition.prizeText,
      penaltyText: competition.penaltyText,
      stakeAmount: competition.stakeAmount,
      stakeCurrency: competition.stakeCurrency,
      myStakeAccepted: Boolean(me?.stakeAcceptedAt),
      pendingSuggestionCount,
      settlement,
      tiebreakerEnabled: competition.tiebreakerEnabled,
      tiebreaker: competition.tiebreaker
        ? await tiebreakerView(opts.prisma, competition, competition.tiebreaker, request.user.id)
        : null,
      id: competition.id,
      templateId: competition.templateId,
      guildId: competition.guildId,
      guildName: competition.guild?.name ?? null,
      creatorId: competition.creatorId,
      name: competition.name,
      description: competition.description,
      sportCategory: competition.sportCategory,
      metricType: competition.metricType,
      winCondition: competition.winCondition,
      targetValue: competition.targetValue,
      unitLabel: competition.unitLabel ?? null,
      personalDays: seen.personalDays,
      rulesConfig,
      currentPeriod,
      schedulePreview,
      startTime: seen.startTime.toISOString(),
      endTime: seen.endTime.toISOString(),
      status: competition.status,
      calculatedXpPool: competition.calculatedXpPool,
      winnerUserId: competition.winnerUserId,
      settledAt: competition.settledAt?.toISOString() ?? null,
      joined: isParticipant,
      canDelete: canManage,
      canCancel:
        canManage && competition.status !== 'COMPLETED' && competition.status !== 'CANCELLED',
      payoutBreakdown: {
        rule: payoutRule,
        firstPlaceXp,
        secondPlaceXp,
        thirdPlaceXp: 0,
      },
      participants: participantDtos,
      analytics,
    };
  });

  fastify.post('/api/v1/competitions/:competitionId/join', async (request, reply) => {
    const parsed = competitionParamSchema.safeParse(request.params);
    if (!parsed.success) return reply.code(400).send({ error: 'Invalid competitionId' });

    const joinBody = joinBodySchema.safeParse(request.body);
    const acceptStake = joinBody.success ? Boolean(joinBody.data?.acceptStake) : false;

    const competition = await opts.prisma.competition.findUnique({
      where: { id: parsed.data.competitionId },
    });
    if (!competition) return reply.code(404).send({ error: 'Not Found' });
    if (competition.status === 'COMPLETED' || competition.status === 'CANCELLED') {
      return reply.code(400).send({ error: 'Bad Request', message: 'Competition is no longer open' });
    }
    if (competition.stakeType !== 'XP_ONLY' && !acceptStake) {
      return reply.code(400).send({
        error: 'Stake Not Accepted',
        message:
          competition.stakeType === 'MONEY'
            ? `Joining means agreeing to pay ${competition.stakeAmount} ${competition.stakeCurrency ?? 'EUR'} to the winner if you lose (settled outside the app). Send acceptStake: true to confirm.`
            : 'This challenge has a prize and penalty. Send acceptStake: true to confirm you agree.',
      });
    }
    if (competition.guildId) {
      const member = await opts.prisma.guildMember.findUnique({
        where: { guildId_userId: { guildId: competition.guildId, userId: request.user.id } },
      });
      if (!member) {
        return reply.code(403).send({ error: 'Forbidden', message: 'Join the guild first' });
      }
    }

    await opts.prisma.competitionParticipant.upsert({
      where: {
        competitionId_userId: {
          competitionId: competition.id,
          userId: request.user.id,
        },
      },
      create: {
        competitionId: competition.id,
        userId: request.user.id,
        stakeAcceptedAt: competition.stakeType !== 'XP_ONLY' ? new Date() : null,
        skippedDates: missedBeforeJoining(competition, request.user.timezone),
      },
      update: competition.stakeType !== 'XP_ONLY' ? { stakeAcceptedAt: new Date() } : {},
    });
    await refreshBounds(opts.prisma, competition.id);

    const participantCount = await opts.prisma.competitionParticipant.count({
      where: { competitionId: competition.id },
    });
    const durationHours = Math.max(
      0,
      (competition.endTime.getTime() - competition.startTime.getTime()) / 3_600_000,
    );
    const estPool = calculateXpPool({
      sportCategory: competition.sportCategory,
      metricType: competition.metricType,
      winCondition: competition.winCondition,
      targetValue: competition.targetValue,
      durationHours,
      activeParticipants: Math.max(2, participantCount),
    });

    await opts.prisma.competition.update({
      where: { id: competition.id },
      data: { calculatedXpPool: estPool.poolXp },
    });

    return { joined: true, participantCount, calculatedXpPool: estPool.poolXp };
  });

  fastify.post('/api/v1/competitions/:competitionId/leave', async (request, reply) => {
    const parsed = competitionParamSchema.safeParse(request.params);
    if (!parsed.success) return reply.code(400).send({ error: 'Invalid competitionId' });

    const competition = await opts.prisma.competition.findUnique({
      where: { id: parsed.data.competitionId },
    });
    if (!competition) return reply.code(404).send({ error: 'Not Found' });
    if (competition.status === 'COMPLETED') {
      return reply.code(400).send({ error: 'Bad Request', message: 'Cannot leave a completed competition' });
    }

    await opts.prisma.competitionParticipant.deleteMany({
      where: {
        competitionId: competition.id,
        userId: request.user.id,
      },
    });
    return { left: true };
  });

  fastify.post('/api/v1/competitions/:competitionId/cancel', async (request, reply) => {
    const parsed = competitionParamSchema.safeParse(request.params);
    if (!parsed.success) return reply.code(400).send({ error: 'Invalid competitionId' });

    const competition = await opts.prisma.competition.findUnique({
      where: { id: parsed.data.competitionId },
    });
    if (!competition) return reply.code(404).send({ error: 'Not Found' });
    if (competition.status === 'COMPLETED') {
      return reply.code(400).send({ error: 'Bad Request', message: 'Cannot cancel a completed competition' });
    }

    let allowed = competition.creatorId === request.user.id || request.user.isAdmin;
    if (!allowed && competition.guildId) {
      const access = await getMemberEffectivePermissions(
        opts.prisma,
        competition.guildId,
        request.user.id,
      );
      allowed = Boolean(access && hasGuildPermission(access.resolved, 'MANAGE_COMPETITIONS'));
    }
    if (!allowed) {
      return reply.code(403).send({ error: 'Forbidden' });
    }

    await opts.prisma.competition.update({
      where: { id: competition.id },
      data: { status: 'CANCELLED' },
    });

    return { status: 'CANCELLED' };
  });

  /** Changes the zone a challenge counts its days in, and recounts everyone's days. */
  fastify.patch('/api/v1/competitions/:competitionId/timezone', async (request, reply) => {
    const params = competitionParamSchema.safeParse(request.params);
    if (!params.success) return reply.code(400).send({ error: 'Invalid competitionId' });
    const timezone = (request.body as { timezone?: unknown } | null)?.timezone;
    const valid = competitionRulesConfigSchema.shape.timezone.safeParse(timezone);
    if (typeof timezone !== 'string' || !timezone.trim() || !valid.success) {
      return reply.code(400).send({ error: 'Bad Request', message: 'Unknown timezone' });
    }

    const competition = await opts.prisma.competition.findUnique({
      where: { id: params.data.competitionId },
      include: { participants: { select: { userId: true } } },
    });
    if (!competition) return reply.code(404).send({ error: 'Not Found' });

    let allowed = competition.creatorId === request.user.id || request.user.isAdmin;
    if (!allowed && competition.guildId) {
      const access = await getMemberEffectivePermissions(opts.prisma, competition.guildId, request.user.id);
      allowed = Boolean(access && hasGuildPermission(access.resolved, 'MANAGE_COMPETITIONS'));
    }
    if (!allowed) {
      return reply.code(403).send({
        error: 'Forbidden',
        message: 'Only the challenge creator or a guild manager can change its timezone',
      });
    }
    if (competition.status !== 'ACTIVE' && competition.status !== 'UPCOMING') {
      return reply.code(409).send({ error: 'Conflict', message: 'This challenge is already over' });
    }

    const rules = parseRulesConfig(competition.rulesConfig) ?? competitionRulesConfigSchema.parse({});
    const next = valid.data;
    if (isPersonal(competition)) {
      return reply.code(409).send({ error: 'Conflict', message: "This challenge follows each player's own clock." });
    }
    if (next !== rules.timezone) {
      // One that has not begun still begins at the same time of day, in the new zone.
      const shift = (date: Date) =>
        competition.status === 'UPCOMING' ? keepWallClock(date, rules.timezone, next) : date;
      await opts.prisma.$transaction(async (tx) => {
        await tx.competition.update({
          where: { id: competition.id },
          data: {
            rulesConfig: { ...rules, timezone: next } as Prisma.InputJsonValue,
            startTime: shift(competition.startTime),
            endTime: shift(competition.endTime),
          },
        });
        if (competition.guildId) {
          await tx.guildEvent.create({
            data: {
              guildId: competition.guildId,
              actorUserId: request.user.id,
              eventType: 'COMPETITION_TIMEZONE_CHANGED',
              summary: `${request.user.username} moved challenge "${competition.name}" to ${next} time.`,
            },
          });
        }
      });
      for (const { userId } of competition.participants) {
        await recalculateParticipantProgress(opts.prisma, null, userId, [competition.metricType]);
      }
    }
    return { id: competition.id, timezone: next };
  });

  /** Turns the tiebreaker for a shared 1st place on or off, and tells the other players. */
  fastify.patch('/api/v1/competitions/:competitionId/tiebreaker', async (request, reply) => {
    const params = competitionParamSchema.safeParse(request.params);
    const body = z.object({ enabled: z.boolean() }).safeParse(request.body);
    if (!params.success || !body.success) return reply.code(400).send({ error: 'Bad Request' });
    const { enabled } = body.data;

    const competition = await opts.prisma.competition.findUnique({
      where: { id: params.data.competitionId },
      include: { participants: { select: { userId: true } } },
    });
    if (!competition) return reply.code(404).send({ error: 'Not Found' });
    let allowed = competition.creatorId === request.user.id || request.user.isAdmin;
    if (!allowed && competition.guildId) {
      const access = await getMemberEffectivePermissions(opts.prisma, competition.guildId, request.user.id);
      allowed = Boolean(access && hasGuildPermission(access.resolved, 'MANAGE_COMPETITIONS'));
    }
    if (!allowed) {
      return reply.code(403).send({
        error: 'Forbidden',
        message: 'Only the challenge creator or a guild manager can change this',
      });
    }

    await opts.prisma.$transaction(async (tx) => {
      const changed = await tx.competition.updateMany({
        where: {
          id: competition.id,
          status: { in: ['ACTIVE', 'UPCOMING'] },
          tiebreakerEnabled: !enabled,
        },
        data: { tiebreakerEnabled: enabled },
      });
      if (changed.count === 0) return;
      for (const { userId } of competition.participants) {
        if (userId === request.user.id) continue;
        await createNotification(tx, {
          userId,
          type: 'TIEBREAKER',
          title: competition.name,
          body: enabled
            ? 'Tiebreakers are now on: if 1st place is tied at the end, the tied players can vote to play it off.'
            : 'Tiebreakers are now off: a tie for 1st place is split evenly.',
          data: { competitionId: competition.id },
        });
      }
    });
    const now = await opts.prisma.competition.findUniqueOrThrow({ where: { id: competition.id } });
    if (now.tiebreakerEnabled !== enabled) {
      return reply.code(409).send({ error: 'Conflict', message: 'This challenge is already over' });
    }
    return { id: competition.id, tiebreakerEnabled: enabled };
  });

  // The phase and round say which question is being answered, so a late tap cannot answer the next one.
  const answerSchema = z.object({
    phase: z.enum(['CONSENT', 'VOTE', 'JUDGE']),
    round: z.number().int().min(1),
    choices: z.array(z.string().max(64)).min(1).max(60),
  });

  fastify.post('/api/v1/competitions/:competitionId/tiebreaker/vote', async (request, reply) => {
    const params = competitionParamSchema.safeParse(request.params);
    const body = answerSchema.safeParse(request.body);
    if (!params.success || !body.success) {
      return reply.code(400).send({ error: 'Bad Request', message: 'Pick at least one option' });
    }
    const result = await actOnTiebreaker(opts.prisma, opts.redis ?? null, params.data.competitionId, request.user.id, body.data);
    return 'error' in result ? reply.code(result.code).send({ error: result.error, message: result.error }) : result;
  });

  fastify.post('/api/v1/competitions/:competitionId/tiebreaker/suggestion', async (request, reply) => {
    const params = competitionParamSchema.safeParse(request.params);
    if (!params.success) return reply.code(400).send({ error: 'Invalid competitionId' });
    const raw = (request.body as { rule?: unknown } | null)?.rule ?? null;
    const rule = raw === null ? null : ruleSchema.safeParse(raw);
    if (rule && !rule.success) {
      return reply.code(400).send({
        error: 'Validation Error',
        message: 'Check the suggestion: something is missing or out of range',
        details: rule.error.flatten(),
      });
    }
    const result = await actOnTiebreaker(opts.prisma, opts.redis ?? null, params.data.competitionId, request.user.id, {
      phase: 'SUGGEST',
      rule: rule?.data ?? null,
    });
    return 'error' in result ? reply.code(result.code).send({ error: result.error, message: result.error }) : result;
  });

  fastify.delete('/api/v1/competitions/:competitionId', async (request, reply) => {
    const parsed = competitionParamSchema.safeParse(request.params);
    if (!parsed.success) return reply.code(400).send({ error: 'Invalid competitionId' });

    const competition = await opts.prisma.competition.findUnique({
      where: { id: parsed.data.competitionId },
    });
    if (!competition) return reply.code(404).send({ error: 'Not Found' });

    let allowed = competition.creatorId === request.user.id || request.user.isAdmin;
    if (!allowed && competition.guildId) {
      const access = await getMemberEffectivePermissions(
        opts.prisma,
        competition.guildId,
        request.user.id,
      );
      allowed = Boolean(access && hasGuildPermission(access.resolved, 'MANAGE_COMPETITIONS'));
    }
    if (!allowed) {
      return reply.code(403).send({
        error: 'Forbidden',
        message: 'Only the challenge creator or a guild manager can delete this challenge',
      });
    }

    await opts.prisma.$transaction(async (tx) => {
      if (competition.guildId) {
        await tx.guildEvent.create({
          data: {
            guildId: competition.guildId,
            actorUserId: request.user.id,
            eventType: 'COMPETITION_DELETED',
            summary: `${request.user.username} deleted challenge "${competition.name}".`,
          },
        });
      }
      await preserveDailyPosts(tx, competition);
      await tx.competition.delete({ where: { id: competition.id } });
    }, { timeout: 120_000 }); // snapshotting a long challenge takes more than the 5s default

    return { deleted: true, id: competition.id };
  });
};
