import { calendarsOf, logsUntil, personalDates } from './calendar-service.js';
import { logDate } from './day-service.js';
import { payOut, tiedForFirst } from './payout.js';
import { openTiebreaker } from './tiebreaker-service.js';
import type { MetricType, PrismaClient, SportCategory, WinCondition } from '@prisma/client';
import type { Redis } from 'ioredis';
import { invalidateGuildLeaderboardCache } from '../lib/redis.js';
import {
  evaluateParticipantLogs,
  getDisqualificationThreshold,
  parseRulesConfig,
  previewCompetitionSchedule,
  type CompetitionRulesConfig,
  type CurrentPeriodInfo,
  type EvaluatableLog,
} from './rules-engine.js';
import {
  calculateXpPool,
  METRIC_MIN_THRESHOLDS,
} from './xp-engine.js';

export interface CompetitionSchedulerHooks {
  scheduleLifecycle?: (competitionId: string, startTime: Date, endTime: Date) => Promise<void>;
}

function usesRulesEvaluation(winCondition: WinCondition, rawRules: unknown): boolean {
  const rules = parseRulesConfig(rawRules);
  if (
    winCondition === 'DAILY_QUOTA_STREAK' ||
    winCondition === 'LAST_STANDING' ||
    winCondition === 'MULTI_METRIC_POINTS'
  ) {
    return true;
  }
  if (!rules) return false;
  return Boolean(
    rules.cadence !== 'NONE' ||
      rules.exerciseFilter ||
      rules.dailyCap != null ||
      rules.weekendMultiplier != null ||
      rules.metricWeights?.length ||
      getDisqualificationThreshold(winCondition, rules) != null,
  );
}

/**
 * Every log needed to evaluate several challenges at once, in one query. It is a superset for any
 * one of them; the evaluator narrows it to the challenge's own window.
 */
export async function loadRuleLogs(
  prisma: PrismaClient,
  competitions: Array<{
    id: string;
    status: string;
    winCondition: WinCondition;
    startTime: Date;
    endTime: Date;
    startDate: string | null;
    endDate: string | null;
    rulesConfig: unknown;
    participants: Array<{ userId: string }>;
  }>,
  viewerId: string,
): Promise<Array<EvaluatableLog & { userId: string }>> {
  const userIds = new Set<string>();
  const evaluated = competitions.filter((c) => {
    const rules = parseRulesConfig(c.rulesConfig);
    const periodic = rules != null && rules.cadence !== 'NONE';
    const live =
      c.status === 'ACTIVE' &&
      (periodic || getDisqualificationThreshold(c.winCondition, rules) != null);
    if (live) c.participants.forEach((p) => userIds.add(p.userId));
    if (periodic && c.participants.some((p) => p.userId === viewerId)) userIds.add(viewerId);
    return live || periodic;
  });
  if (userIds.size === 0) return [];

  return prisma.activityLog.findMany({
    where: {
      userId: { in: [...userIds] },
      recordedAt: {
        gte: new Date(Math.min(...evaluated.map((c) => c.startTime.getTime()))),
        lte: new Date(Math.max(...evaluated.map((c) => logsUntil(c).getTime()))),
      },
      OR: [{ competitionId: null }, { competitionId: { in: evaluated.map((c) => c.id) } }],
    },
    select: {
      userId: true,
      metricType: true,
      value: true,
      recordedAt: true,
      localDate: true,
      metadata: true,
      competitionId: true,
    },
  });
}

export async function refreshActiveCompetitionRulesIfNeeded(
  prisma: PrismaClient,
  competition: {
    id: string;
    status: string;
    metricType: MetricType;
    winCondition: WinCondition;
    targetValue: number | null;
    startTime: Date;
    endTime: Date;
    startDate: string | null;
    endDate: string | null;
    rulesConfig: unknown;
    participants: Array<{
      userId: string;
      currentValue: number;
      completedPeriods: number;
      missedPeriods: number;
      isEliminated: boolean;
      goalCompletedAt: Date | null;
    }>;
  },
  prefetchedLogs?: Array<EvaluatableLog & { userId: string }>,
  now = new Date(),
): Promise<void> {
  if (competition.status !== 'ACTIVE' || competition.participants.length === 0) return;

  const rules = parseRulesConfig(competition.rulesConfig);
  const needsLiveRefresh =
    getDisqualificationThreshold(competition.winCondition, rules) != null ||
    (rules != null && rules.cadence !== 'NONE');
  if (!needsLiveRefresh) return;

  const participantIds = competition.participants.map((p) => p.userId);
  const logs =
    prefetchedLogs ??
    (await prisma.activityLog.findMany({
      where: {
        userId: { in: participantIds },
        recordedAt: { gte: competition.startTime, lte: logsUntil(competition) },
        OR: [{ competitionId: null }, { competitionId: competition.id }],
      },
      select: {
        userId: true,
        metricType: true,
        value: true,
        recordedAt: true,
        localDate: true,
        metadata: true,
        competitionId: true,
      },
    }));

  const logsByUser = new Map<string, EvaluatableLog[]>();
  for (const log of logs) {
    const arr = logsByUser.get(log.userId);
    if (arr) {
      arr.push(log);
    } else {
      logsByUser.set(log.userId, [log]);
    }
  }

  const calendars = await calendarsOf(prisma, competition, now);
  for (const participant of competition.participants) {
    const userLogs = logsByUser.get(participant.userId) ?? [];
    const evaluated = evaluateParticipantLogs({
      logs: userLogs,
      competitionId: competition.id,
      metricType: competition.metricType,
      winCondition: competition.winCondition,
      targetValue: competition.targetValue,
      startTime: competition.startTime,
      endTime: competition.endTime,
      rules,
      now,
      finalizeAllPeriods: false,
      calendar: calendars.get(participant.userId),
    });

    const changed =
      participant.currentValue !== evaluated.totalScore ||
      participant.completedPeriods !== evaluated.completedPeriods ||
      participant.missedPeriods !== evaluated.missedPeriods ||
      participant.isEliminated !== evaluated.isEliminated;

    if (changed) {
      participant.currentValue = evaluated.totalScore;
      participant.completedPeriods = evaluated.completedPeriods;
      participant.missedPeriods = evaluated.missedPeriods;
      participant.isEliminated = evaluated.isEliminated;

      await prisma.competitionParticipant.update({
        where: {
          competitionId_userId: {
            competitionId: competition.id,
            userId: participant.userId,
          },
        },
        data: {
          currentValue: evaluated.totalScore,
          completedPeriods: evaluated.completedPeriods,
          missedPeriods: evaluated.missedPeriods,
          isEliminated: evaluated.isEliminated,
        },
      });
    }
  }
}

export async function activateDueCompetitions(prisma: PrismaClient, now = new Date()): Promise<number> {
  const result = await prisma.competition.updateMany({
    where: {
      status: 'UPCOMING',
      startTime: { lte: now },
      endTime: { gt: now },
    },
    data: { status: 'ACTIVE' },
  });
  return result.count;
}

export async function getCurrentPeriodForUser(
  prisma: PrismaClient,
  competition: {
    id: string;
    metricType: MetricType;
    winCondition: WinCondition;
    targetValue: number | null;
    startTime: Date;
    endTime: Date;
    startDate: string | null;
    endDate: string | null;
    rulesConfig: unknown;
  },
  userId: string | null,
  now = new Date(),
  prefetchedLogs?: Array<EvaluatableLog & { userId: string }>,
): Promise<CurrentPeriodInfo | null> {
  const rules = parseRulesConfig(competition.rulesConfig);
  if (!rules || rules.cadence === 'NONE') return null;

  const logs = !userId
    ? []
    : prefetchedLogs
      ? prefetchedLogs.filter((log) => log.userId === userId)
      : await prisma.activityLog.findMany({
        where: {
          userId,
          recordedAt: { gte: competition.startTime, lte: logsUntil(competition) },
          OR: [{ competitionId: null }, { competitionId: competition.id }],
        },
        select: {
          metricType: true,
          value: true,
          recordedAt: true,
          localDate: true,
          metadata: true,
          competitionId: true,
        },
      });

  const calendars = await calendarsOf(prisma, competition, now);
  const mine = userId ? calendars.get(userId) : undefined;
  // Nothing is due on a date the player does not have: before their first, or after their last.
  if (mine && (mine.today < mine.startDate || mine.today > mine.endDate)) return null;
  const evalResult = evaluateParticipantLogs({
    logs,
    competitionId: competition.id,
    metricType: competition.metricType,
    winCondition: competition.winCondition,
    targetValue: competition.targetValue,
    startTime: competition.startTime,
    endTime: competition.endTime,
    rules,
    now,
    finalizeAllPeriods: false,
    calendar: mine,
  });

  if (
    evalResult.currentPeriodNumber == null ||
    evalResult.totalPeriods === 0 ||
    evalResult.currentPeriodTarget == null ||
    evalResult.effectiveCurrentTarget == null ||
    evalResult.currentPeriodLabel == null ||
    evalResult.cumulativeTarget == null
  ) {
    return null;
  }

  return {
    periodNumber: evalResult.currentPeriodNumber,
    totalPeriods: evalResult.totalPeriods,
    label: evalResult.currentPeriodLabel,
    target: evalResult.currentPeriodTarget,
    effectiveTarget: evalResult.effectiveCurrentTarget,
    myValue: evalResult.currentPeriodValue,
    cumulativeTarget: evalResult.cumulativeTarget,
    startDateKey: '',
    endDateKey: '',
  };
}

export async function settleCompetition(
  prisma: PrismaClient,
  redis: Redis | null,
  competitionId: string,
  now = new Date(),
): Promise<{ settled: boolean; poolXp: number; winnerUserId: string | null }> {
  const txResult = await prisma.$transaction(async (tx) => {
    // Atomic guard ensures concurrent cron sweep & early FIRST_TO_GOAL never double-pay
    const claim = await tx.competition.updateMany({
      where: {
        id: competitionId,
        status: { in: ['ACTIVE', 'UPCOMING'] },
        // Nothing is paid out while the guild is still voting on an entry.
        logRequests: { none: { status: 'PENDING' } },
      },
      data: {
        status: 'COMPLETED',
      },
    });

    if (claim.count === 0) {
      return { settled: false, poolXp: 0, winnerUserId: null, guildId: null };
    }

    const competition = await tx.competition.findUniqueOrThrow({
      where: { id: competitionId },
      include: {
        participants: true,
      },
    });

    const rules = parseRulesConfig(competition.rulesConfig);
    const shouldEvalRules = usesRulesEvaluation(competition.winCondition, competition.rulesConfig);

    // Finalize period evaluations (grace days & eliminations) as of endTime
    const participantStates = [...competition.participants];
    let cumulativeTarget: number | null = competition.targetValue;

    if (shouldEvalRules) {
      const calendars = await calendarsOf(tx, competition, competition.endTime);
      for (let i = 0; i < participantStates.length; i++) {
        const p = participantStates[i]!;
        const logs = await tx.activityLog.findMany({
          where: {
            userId: p.userId,
            recordedAt: { gte: competition.startTime, lte: logsUntil(competition) },
            OR: [{ competitionId: null }, { competitionId: competition.id }],
          },
          select: {
            metricType: true,
            value: true,
            recordedAt: true,
            localDate: true,
            metadata: true,
            competitionId: true,
          },
        });
        const evaluated = evaluateParticipantLogs({
          logs,
          competitionId: competition.id,
          metricType: competition.metricType,
          winCondition: competition.winCondition,
          targetValue: competition.targetValue,
          startTime: competition.startTime,
          endTime: competition.endTime,
          rules,
          now: competition.endTime,
          finalizeAllPeriods: true,
          calendar: calendars.get(p.userId),
        });
        cumulativeTarget = evaluated.cumulativeTarget ?? cumulativeTarget;

        const updatedP = await tx.competitionParticipant.update({
          where: {
            competitionId_userId: {
              competitionId,
              userId: p.userId,
            },
          },
          data: {
            currentValue: evaluated.totalScore,
            completedPeriods: evaluated.completedPeriods,
            missedPeriods: evaluated.missedPeriods,
            isEliminated: evaluated.isEliminated,
          },
        });
        participantStates[i] = updatedP;
      }
    }

    const minThreshold = METRIC_MIN_THRESHOLDS[competition.metricType];
    const activeParticipants = participantStates.filter((p) => {
      if (competition.winCondition === 'GOAL_COMPLETION' && competition.targetValue != null) {
        return p.currentValue >= minThreshold && p.currentValue >= competition.targetValue;
      }
      if (
        competition.winCondition === 'DAILY_QUOTA_STREAK' ||
        competition.winCondition === 'LAST_STANDING'
      ) {
        return p.completedPeriods >= 1 || p.currentValue >= minThreshold;
      }
      return p.currentValue >= minThreshold;
    });

    const durationHours = Math.max(
      0,
      (competition.endTime.getTime() - competition.startTime.getTime()) / 3_600_000,
    );

    const maxOutput =
      activeParticipants.length > 0
        ? Math.max(...activeParticipants.map((p) => p.currentValue))
        : 0;

    const poolResult = calculateXpPool({
      sportCategory: competition.sportCategory,
      metricType: competition.metricType,
      winCondition: competition.winCondition,
      targetValue: cumulativeTarget ?? competition.targetValue,
      durationHours,
      activeParticipants: activeParticipants.length,
      averageWinningOutput: maxOutput > 0 ? maxOutput : null,
    });

    const scored = { ...competition, participants: participantStates };
    const targetValue = cumulativeTarget ?? competition.targetValue;
    if (competition.tiebreakerEnabled) {
      const tied = tiedForFirst(scored, poolResult.poolXp, targetValue);
      if (tied.length > 1) {
        await openTiebreaker(tx, scored, tied, poolResult.poolXp, targetValue, now);
        return { settled: true, poolXp: poolResult.poolXp, winnerUserId: null, guildId: competition.guildId };
      }
    }
    const winnerUserId = await payOut(tx, scored, { poolXp: poolResult.poolXp, targetValue, now });

    return {
      settled: true,
      poolXp: poolResult.poolXp,
      winnerUserId,
      guildId: competition.guildId,
    };
  });

  if (txResult.settled && txResult.guildId) {
    await invalidateGuildLeaderboardCache(redis, txResult.guildId);
  }

  return {
    settled: txResult.settled,
    poolXp: txResult.poolXp,
    winnerUserId: txResult.winnerUserId,
  };
}

/** A delayed job can outlive the end it was queued for: the end moves as players travel. */
export async function settleIfDue(
  prisma: PrismaClient,
  redis: Redis | null,
  competitionId: string,
  now = new Date(),
): Promise<void> {
  const due = await prisma.competition.count({ where: { id: competitionId, endTime: { lte: now } } });
  if (due > 0) await settleCompetition(prisma, redis, competitionId, now);
}

export async function settleExpiredCompetitions(
  prisma: PrismaClient,
  redis: Redis | null,
  now = new Date(),
): Promise<number> {
  const expired = await prisma.competition.findMany({
    where: {
      status: { in: ['ACTIVE', 'UPCOMING'] },
      endTime: { lte: now },
    },
    select: { id: true },
  });

  let count = 0;
  for (const comp of expired) {
    const result = await settleCompetition(prisma, redis, comp.id, now);
    if (result.settled) count++;
  }
  return count;
}

export async function recalculateParticipantProgress(
  prisma: PrismaClient,
  redis: Redis | null,
  userId: string,
  metricTypes: MetricType[],
): Promise<string[]> {
  if (metricTypes.length === 0) return [];
  const uniqueMetrics = [...new Set(metricTypes)];
  const now = new Date();

  const participations = await prisma.competitionParticipant.findMany({
    where: {
      userId,
      competition: {
        status: 'ACTIVE',
        OR: [
          { metricType: { in: uniqueMetrics } },
          { winCondition: 'MULTI_METRIC_POINTS' },
        ],
      },
    },
    include: {
      competition: {
        include: {
          participants: {
            select: { userId: true, goalCompletedAt: true },
          },
        },
      },
    },
  });

  const updatedCompetitionIds: string[] = [];

  for (const participation of participations) {
    const comp = participation.competition;
    const rules = parseRulesConfig(comp.rulesConfig);

    // Skip MULTI_METRIC_POINTS competitions whose weights don't reference any touched metric
    if (comp.winCondition === 'MULTI_METRIC_POINTS' && rules?.metricWeights?.length) {
      const touchesWeight = rules.metricWeights.some((w) => uniqueMetrics.includes(w.metricType));
      if (!touchesWeight && !uniqueMetrics.includes(comp.metricType)) {
        continue;
      }
    }

    let totalValue = 0;
    let completedPeriods = 0;
    let missedPeriods = 0;
    let isEliminated = false;
    let effectiveTargetForXp = comp.targetValue;
    let reachedGoal = false;
    const calendar = (await calendarsOf(prisma, comp, now)).get(userId);

    if (usesRulesEvaluation(comp.winCondition, comp.rulesConfig)) {
      const logs = await prisma.activityLog.findMany({
        where: {
          userId,
          recordedAt: { gte: comp.startTime, lte: logsUntil(comp) },
          OR: [{ competitionId: null }, { competitionId: comp.id }],
        },
        select: {
          metricType: true,
          value: true,
          recordedAt: true,
          localDate: true,
          metadata: true,
          competitionId: true,
        },
      });
      const evaluated = evaluateParticipantLogs({
        logs,
        competitionId: comp.id,
        metricType: comp.metricType,
        winCondition: comp.winCondition,
        targetValue: comp.targetValue,
        startTime: comp.startTime,
        endTime: comp.endTime,
        rules,
        now,
        finalizeAllPeriods: false,
        calendar,
      });
      totalValue = evaluated.totalScore;
      completedPeriods = evaluated.completedPeriods;
      missedPeriods = evaluated.missedPeriods;
      isEliminated = evaluated.isEliminated;
      effectiveTargetForXp = evaluated.cumulativeTarget ?? comp.targetValue;
      reachedGoal =
        effectiveTargetForXp != null &&
        effectiveTargetForXp > 0 &&
        totalValue >= effectiveTargetForXp;
    } else if (calendar) {
      const logs = await prisma.activityLog.findMany({
        where: {
          userId,
          metricType: comp.metricType,
          recordedAt: { gte: comp.startTime, lte: logsUntil(comp) },
          OR: [{ competitionId: null }, { competitionId: comp.id }],
        },
        select: { value: true, recordedAt: true, localDate: true },
      });
      const sum = logs
        .filter((log) => {
          const date = logDate(log, calendar.zone);
          return date >= calendar.startDate && date <= calendar.endDate;
        })
        .reduce((total, log) => total + log.value, 0);
      totalValue = Number(sum.toFixed(2));
      reachedGoal =
        comp.targetValue != null && comp.targetValue > 0 && totalValue >= comp.targetValue;
    } else {
      const agg = await prisma.activityLog.aggregate({
        where: {
          userId,
          metricType: comp.metricType,
          recordedAt: {
            gte: comp.startTime,
            lte: comp.endTime,
          },
          OR: [{ competitionId: null }, { competitionId: comp.id }],
        },
        _sum: { value: true },
      });
      totalValue = Number((agg._sum.value ?? 0).toFixed(2));
      reachedGoal =
        comp.targetValue != null && comp.targetValue > 0 && totalValue >= comp.targetValue;
    }

    const nextGoalCompletedAt =
      !isEliminated && reachedGoal && !participation.goalCompletedAt
        ? now
        : participation.goalCompletedAt;

    await prisma.competitionParticipant.update({
      where: {
        competitionId_userId: {
          competitionId: comp.id,
          userId,
        },
      },
      data: {
        currentValue: totalValue,
        completedPeriods,
        missedPeriods,
        isEliminated,
        goalCompletedAt: nextGoalCompletedAt,
      },
    });

    updatedCompetitionIds.push(comp.id);

    // Update estimated XP pool dynamically
    const durationHours = Math.max(
      0,
      (comp.endTime.getTime() - comp.startTime.getTime()) / 3_600_000,
    );
    const estPool = calculateXpPool({
      sportCategory: comp.sportCategory,
      metricType: comp.metricType,
      winCondition: comp.winCondition,
      targetValue: effectiveTargetForXp,
      durationHours,
      activeParticipants: Math.max(2, comp.participants.length),
      averageWinningOutput: Math.max(totalValue, effectiveTargetForXp ?? 0),
    });
    if (estPool.poolXp !== comp.calculatedXpPool) {
      await prisma.competition.update({
        where: { id: comp.id },
        data: { calculatedXpPool: estPool.poolXp },
      });
    }

    // Early settlement for FIRST_TO_GOAL once all paying slots are clinched by non-disqualified players
    if (
      comp.winCondition === 'FIRST_TO_GOAL' &&
      comp.targetValue != null &&
      reachedGoal &&
      !isEliminated
    ) {
      const totalParticipants = comp.participants.length;
      if (totalParticipants >= 2) {
        const finishersCount = await prisma.competitionParticipant.count({
          where: {
            competitionId: comp.id,
            goalCompletedAt: { not: null },
            isEliminated: false,
          },
        });
        const requiredFinishers = totalParticipants >= 4 ? 2 : 1;
        if (finishersCount >= requiredFinishers) {
          await settleCompetition(prisma, redis, comp.id, now);
        }
      }
    }
  }

  return updatedCompetitionIds;
}

export async function previewCompetitionXp(input: {
  sportCategory: SportCategory;
  metricType: MetricType;
  winCondition: WinCondition;
  targetValue?: number | null;
  durationHours: number;
  activeParticipants: number;
  averageWinningOutput?: number | null;
  startTime?: string | null;
  endTime?: string | null;
  unitLabel?: string | null;
  rulesConfig?: CompetitionRulesConfig | null;
  userTimezone?: string | null;
}) {
  const start = input.startTime ? new Date(input.startTime) : new Date();
  const end = input.endTime
    ? new Date(input.endTime)
    : new Date(start.getTime() + Math.max(1, input.durationHours) * 3_600_000);
  const resolvedDurationHours = Math.max(
    0,
    input.startTime && input.endTime
      ? (end.getTime() - start.getTime()) / 3_600_000
      : input.durationHours,
  );

  const zone = input.rulesConfig?.timezone || input.userTimezone;
  const schedulePreview = previewCompetitionSchedule({
    dates: zone ? personalDates(input.winCondition, start, end, zone) : null,
    startTime: start,
    endTime: end,
    metricType: input.metricType,
    winCondition: input.winCondition,
    targetValue: input.targetValue ?? null,
    unitLabel: input.unitLabel ?? null,
    rulesConfig: input.rulesConfig ?? null,
  });

  const effectiveTarget =
    schedulePreview.totalPeriods > 0 && schedulePreview.cumulativeTarget > 0
      ? schedulePreview.cumulativeTarget
      : input.targetValue ?? null;

  const pool = calculateXpPool({
    sportCategory: input.sportCategory,
    metricType: input.metricType,
    winCondition: input.winCondition,
    targetValue: effectiveTarget,
    durationHours: resolvedDurationHours,
    activeParticipants: input.activeParticipants,
    averageWinningOutput: input.averageWinningOutput ?? effectiveTarget,
  });
  const firstPlaceXp =
    pool.poolXp <= 0
      ? 0
      : input.activeParticipants >= 4
        ? Math.round(pool.poolXp * 0.75)
        : pool.poolXp;
  const secondPlaceXp =
    pool.poolXp <= 0 || input.activeParticipants < 4 ? 0 : pool.poolXp - firstPlaceXp;

  return {
    ...pool,
    payoutPreview: {
      rule: input.activeParticipants >= 4 ? 'TOP_HEAVY_75_25' : 'WINNER_TAKES_ALL_100',
      firstPlaceXp,
      secondPlaceXp,
      thirdPlaceXp: 0,
    },
    schedulePreview,
  };
}
