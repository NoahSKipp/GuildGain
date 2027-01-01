import type { Prisma, PrismaClient } from '@prisma/client';

type Db = PrismaClient | Prisma.TransactionClient;

export async function createNotification(
  db: Db,
  input: {
    userId: string;
    type: string;
    title: string;
    body: string;
    data?: Record<string, unknown>;
  },
): Promise<void> {
  await db.notification.create({
    data: {
      userId: input.userId,
      type: input.type,
      title: input.title,
      body: input.body,
      data: (input.data ?? {}) as Prisma.InputJsonValue,
    },
  });
}

export interface StakeSettlementLine {
  fromUserId: string;
  toUserId: string;
  amount: number;
  currency: string;
}

/** Everyone who shares 1st place in a finished challenge; empty when nobody won. */
export function winnerIds(competition: {
  winnerUserId: string | null;
  participants: Array<{ userId: string; finalRank: number | null; isEliminated: boolean }>;
}): string[] {
  if (!competition.winnerUserId) return [];
  const shared = competition.participants
    .filter((p) => p.finalRank === 1 && !p.isEliminated)
    .map((p) => p.userId);
  return shared.length > 0 ? shared : [competition.winnerUserId];
}

/**
 * MONEY stakes are agreed in-app but paid outside it. Every participant who accepted the stake
 * and did not win owes `stakeAmount`, split between the winners when several share 1st place.
 */
export function computeMoneySettlement(input: {
  stakeType: string;
  stakeAmount: number | null;
  stakeCurrency: string | null;
  winnerUserIds: string[];
  participants: Array<{ userId: string; stakeAcceptedAt: Date | null }>;
}): StakeSettlementLine[] {
  const { winnerUserIds: winners } = input;
  if (input.stakeType !== 'MONEY' || !input.stakeAmount || input.stakeAmount <= 0 || winners.length === 0) {
    return [];
  }
  const currency = input.stakeCurrency ?? 'EUR';
  const cents = Math.round(input.stakeAmount * 100);
  const share = Math.floor(cents / winners.length);
  const spare = cents - share * winners.length;
  return input.participants
    .filter((p) => !winners.includes(p.userId) && p.stakeAcceptedAt)
    .flatMap((p, loser) =>
      winners.map((toUserId, i) => ({
        fromUserId: p.userId,
        toUserId,
        // The odd cents go to a different winner for each loser.
        amount: (share + ((i + loser) % winners.length < spare ? 1 : 0)) / 100,
        currency,
      })),
    )
    .filter((line) => line.amount > 0);
}

export async function notifySettlement(
  db: Db,
  competition: {
    id: string;
    name: string;
    stakeType: string;
    stakeAmount: number | null;
    stakeCurrency: string | null;
    prizeText: string | null;
    penaltyText: string | null;
    winnerUserIds: string[];
    participants: Array<{ userId: string; stakeAcceptedAt: Date | null }>;
  },
): Promise<void> {
  const winners = competition.winnerUserIds;
  if (competition.stakeType === 'XP_ONLY' || winners.length === 0) return;

  const { name } = competition;
  const money = competition.stakeType === 'MONEY';
  const currency = competition.stakeCurrency ?? 'EUR';
  const lines = computeMoneySettlement(competition);
  const tied = winners.length > 1;
  const everyoneTied = tied && winners.length === competition.participants.length;

  for (const p of competition.participants) {
    const won = winners.includes(p.userId);
    let body: string;
    if (won) {
      const result = tied ? `You tied for 1st in "${name}" with ${winners.length - 1} other(s).` : `You won "${name}".`;
      const owed = lines.filter((l) => l.toUserId === p.userId);
      const total = Math.round(owed.reduce((sum, l) => sum + l.amount * 100, 0)) / 100;
      if (everyoneTied) {
        body = `${result} Nobody lost, so nobody owes anything.`;
      } else if (money) {
        body = owed.length > 0
          ? `${result} ${owed.length} player(s) owe you ${total} ${currency} in total — settle outside the app.`
          : `${result} Nobody owes anything.`;
      } else {
        body = `${result} Prize${tied ? ' to share' : ''}: ${competition.prizeText ?? 'bragging rights'}.`;
      }
    } else if (money) {
      body = p.stakeAcceptedAt
        ? `You lost "${name}". Pay ${competition.stakeAmount} ${currency} outside the app, ${tied ? `split between the ${winners.length} winners` : 'to the winner'}.`
        : `"${name}" has finished.`;
    } else {
      body = `You lost "${name}". Penalty: ${competition.penaltyText ?? 'none set'}.`;
    }
    await createNotification(db, {
      userId: p.userId,
      type: won ? 'STAKE_WON' : 'STAKE_LOST',
      title: won ? (tied ? 'You tied for 1st!' : 'You won!') : 'Challenge settled',
      body,
      data: { competitionId: competition.id },
    });
  }
}
