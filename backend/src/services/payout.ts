import type { Competition, CompetitionParticipant, Prisma } from '@prisma/client';
import { notifySettlement } from './stakes.js';
import { getLevelProgress, rankAndDistributeXp, type RankedParticipantPayout } from './xp-engine.js';

export type ScoredCompetition = Competition & { participants: CompetitionParticipant[] };

interface PayoutInput {
  poolXp: number;
  targetValue: number | null;
  /** Who won a tiebreaker for 1st place, when one decided it. */
  tiebreakWinners?: string[];
}

function rank(competition: ScoredCompetition, input: PayoutInput): RankedParticipantPayout[] {
  return rankAndDistributeXp({
    ...input,
    winCondition: competition.winCondition,
    metricType: competition.metricType,
    participants: competition.participants,
  });
}

const sharesFirst = (p: RankedParticipantPayout) => p.finalRank === 1 && p.isActive && !p.isEliminated;

export function tiedForFirst(
  competition: ScoredCompetition,
  poolXp: number,
  targetValue: number | null,
): string[] {
  return rank(competition, { poolXp, targetValue }).filter(sharesFirst).map((p) => p.userId);
}

/** Gives a finished challenge its places, XP, winner, event and notifications. Returns the winner. */
export async function payOut(
  tx: Prisma.TransactionClient,
  competition: ScoredCompetition,
  input: PayoutInput & { now: Date },
): Promise<string | null> {
  const { poolXp, now } = input;
  const payouts = rank(competition, input);
  const winnerUserIds = payouts.filter(sharesFirst).map((p) => p.userId);
  const winnerUserId = winnerUserIds[0] ?? null;

  await tx.competition.update({
    where: { id: competition.id },
    data: { calculatedXpPool: poolXp, winnerUserId, settledAt: now },
  });

  for (const payout of payouts) {
    await tx.competitionParticipant.update({
      where: { competitionId_userId: { competitionId: competition.id, userId: payout.userId } },
      data: { finalRank: payout.finalRank, xpAwarded: payout.xpAwarded },
    });
    if (payout.xpAwarded <= 0) continue;

    await tx.xpLedger.create({
      data: {
        userId: payout.userId,
        competitionId: competition.id,
        amount: payout.xpAwarded,
        reason: `Rank #${payout.finalRank} in ${competition.name}`,
      },
    });
    const user = await tx.user.update({
      where: { id: payout.userId },
      data: { totalXp: { increment: payout.xpAwarded } },
      select: { totalXp: true, level: true },
    });
    const level = getLevelProgress(user.totalXp).level;
    if (level !== user.level) {
      await tx.user.update({ where: { id: payout.userId }, data: { level } });
    }
  }

  if (competition.guildId) {
    await tx.guildEvent.create({
      data: {
        guildId: competition.guildId,
        actorUserId: winnerUserId,
        eventType: 'COMPETITION_COMPLETED',
        summary:
          poolXp > 0 && winnerUserId
            ? `"${competition.name}" finished — ${poolXp} XP pool awarded!`
            : `"${competition.name}" finished.`,
        metadata: { competitionId: competition.id, poolXp, winnerUserId },
      },
    });
  }

  await notifySettlement(tx, { ...competition, winnerUserIds });
  return winnerUserId;
}
