import type { MetricType, PrismaClient, SportCategory, WinCondition } from '@prisma/client';
import type { Redis } from 'ioredis';
import { invalidateGuildLeaderboardCache } from '../lib/redis.js';
import {
  evaluateParticipantLogs,
  parseRulesConfig,
  previewCompetitionSchedule,
  type CompetitionRulesConfig,
  type CurrentPeriodInfo,
} from './rules-engine.js';
import {
  calculateXpPool,
  getLevelProgress,
  METRIC_MIN_THRESHOLDS,
  rankAndDistributeXp,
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
      rules.metricWeights?.length,
  );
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
    rulesConfig: unknown;
  },
  userId: string | null,
  now = new Date(),
): Promise<CurrentPeriodInfo | null> {
  const rules = parseRulesConfig(competition.rulesConfig);
  if (!rules || rules.cadence === 'NONE') return null;

  const logs = userId
    ? await prisma.activityLog.findMany({
        where: {
          userId,
          recordedAt: { gte: competition.startTime, lte: competition.endTime },
          OR: [{ competitionId: null }, { competitionId: competition.id }],
        },
        select: {
          metricType: true,
          value: true,
          recordedAt: true,
          metadata: true,
          competitionId: true,
        },
      })
    : [];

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
      },
      data: {
        status: 'COMPLETED',
        settledAt: now,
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
      for (let i = 0; i < participantStates.length; i++) {
        const p = participantStates[i]!;
        const logs = await tx.activityLog.findMany({
          where: {
            userId: p.userId,
            recordedAt: { gte: competition.startTime, lte: competition.endTime },
            OR: [{ competitionId: null }, { competitionId: competition.id }],
          },
          select: {
            metricType: true,
            value: true,
            recordedAt: true,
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

    const payouts = rankAndDistributeXp({
      poolXp: poolResult.poolXp,
      winCondition: competition.winCondition,
      targetValue: cumulativeTarget ?? competition.targetValue,
      metricType: competition.metricType,
      participants: participantStates.map((p) => ({
        userId: p.userId,
        currentValue: p.currentValue,
        goalCompletedAt: p.goalCompletedAt,
        completedPeriods: p.completedPeriods,
        missedPeriods: p.missedPeriods,
        isEliminated: p.isEliminated,
      })),
    });

    const winner = payouts.find((p) => p.finalRank === 1 && p.xpAwarded > 0) ?? payouts[0] ?? null;
    const winnerUserId = winner && winner.isActive ? winner.userId : null;

    await tx.competition.update({
      where: { id: competitionId },
      data: {
        calculatedXpPool: poolResult.poolXp,
        winnerUserId,
      },
    });

    for (const payout of payouts) {
      await tx.competitionParticipant.update({
        where: {
          competitionId_userId: {
            competitionId,
            userId: payout.userId,
          },
        },
        data: {
          finalRank: payout.finalRank,
          xpAwarded: payout.xpAwarded,
        },
      });

      if (payout.xpAwarded > 0) {
        await tx.xpLedger.create({
          data: {
            userId: payout.userId,
            competitionId,
            amount: payout.xpAwarded,
            reason: `Rank #${payout.finalRank} in ${competition.name}`,
          },
        });

        const updatedUser = await tx.user.update({
          where: { id: payout.userId },
          data: {
            totalXp: { increment: payout.xpAwarded },
          },
          select: { id: true, totalXp: true, level: true },
        });

        const nextLevel = getLevelProgress(updatedUser.totalXp).level;
        if (nextLevel !== updatedUser.level) {
          await tx.user.update({
            where: { id: payout.userId },
            data: { level: nextLevel },
          });
        }
      }
    }

    if (competition.guildId) {
      const winnerSummary = winnerUserId
        ? payouts.find((p) => p.userId === winnerUserId)
        : null;
      await tx.guildEvent.create({
        data: {
          guildId: competition.guildId,
          actorUserId: winnerUserId,
          eventType: 'COMPETITION_COMPLETED',
          summary:
            poolResult.poolXp > 0 && winnerSummary
              ? `"${competition.name}" finished — ${poolResult.poolXp} XP pool awarded!`
              : `"${competition.name}" finished.`,
          metadata: {
            competitionId,
            poolXp: poolResult.poolXp,
            winnerUserId,
          },
        },
      });
    }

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

    if (usesRulesEvaluation(comp.winCondition, comp.rulesConfig)) {
      const logs = await prisma.activityLog.findMany({
        where: {
          userId,
          recordedAt: { gte: comp.startTime, lte: comp.endTime },
          OR: [{ competitionId: null }, { competitionId: comp.id }],
        },
        select: {
          metricType: true,
          value: true,
          recordedAt: true,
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
      reachedGoal && !participation.goalCompletedAt ? now : participation.goalCompletedAt;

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

    // Early settlement for FIRST_TO_GOAL once all paying slots are clinched
    if (comp.winCondition === 'FIRST_TO_GOAL' && comp.targetValue != null && reachedGoal) {
      const totalParticipants = comp.participants.length;
      if (totalParticipants >= 2) {
        const finishersCount = await prisma.competitionParticipant.count({
          where: {
            competitionId: comp.id,
            goalCompletedAt: { not: null },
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

  const schedulePreview = previewCompetitionSchedule({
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
