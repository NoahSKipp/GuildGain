import type { MetricType, PrismaClient, SportCategory, WinCondition } from '@prisma/client';
import type { Redis } from 'ioredis';
import { invalidateGuildLeaderboardCache } from '../lib/redis.js';
import {
  calculateXpPool,
  getLevelProgress,
  METRIC_MIN_THRESHOLDS,
  rankAndDistributeXp,
} from './xp-engine.js';

export interface CompetitionSchedulerHooks {
  scheduleLifecycle?: (competitionId: string, startTime: Date, endTime: Date) => Promise<void>;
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

    const minThreshold = METRIC_MIN_THRESHOLDS[competition.metricType];
    const activeParticipants = competition.participants.filter((p) => {
      if (competition.winCondition === 'GOAL_COMPLETION' && competition.targetValue != null) {
        return p.currentValue >= minThreshold && p.currentValue >= competition.targetValue;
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
      targetValue: competition.targetValue,
      durationHours,
      activeParticipants: activeParticipants.length,
      averageWinningOutput: maxOutput > 0 ? maxOutput : null,
    });

    const payouts = rankAndDistributeXp({
      poolXp: poolResult.poolXp,
      winCondition: competition.winCondition,
      targetValue: competition.targetValue,
      metricType: competition.metricType,
      participants: competition.participants.map((p) => ({
        userId: p.userId,
        currentValue: p.currentValue,
        goalCompletedAt: p.goalCompletedAt,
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
        metricType: { in: uniqueMetrics },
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

    const totalValue = Number((agg._sum.value ?? 0).toFixed(2));
    const reachedGoal =
      comp.targetValue != null && comp.targetValue > 0 && totalValue >= comp.targetValue;
    const nextGoalCompletedAt =
      reachedGoal && !participation.goalCompletedAt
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
      targetValue: comp.targetValue,
      durationHours,
      activeParticipants: Math.max(2, comp.participants.length),
      averageWinningOutput: Math.max(totalValue, comp.targetValue ?? 0),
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
}) {
  const pool = calculateXpPool(input);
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
  };
}
