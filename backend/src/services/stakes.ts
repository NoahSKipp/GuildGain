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

/**
 * MONEY stakes are agreed in-app but paid outside it. Every participant who accepted the stake
 * and is not the winner owes the winner `stakeAmount`.
 */
export function computeMoneySettlement(input: {
  stakeType: string;
  stakeAmount: number | null;
  stakeCurrency: string | null;
  winnerUserId: string | null;
  participants: Array<{ userId: string; stakeAcceptedAt: Date | null }>;
}): StakeSettlementLine[] {
  if (
    input.stakeType !== 'MONEY' ||
    !input.stakeAmount ||
    input.stakeAmount <= 0 ||
    !input.winnerUserId
  ) {
    return [];
  }
  const currency = input.stakeCurrency ?? 'EUR';
  return input.participants
    .filter((p) => p.userId !== input.winnerUserId && p.stakeAcceptedAt)
    .map((p) => ({
      fromUserId: p.userId,
      toUserId: input.winnerUserId as string,
      amount: input.stakeAmount as number,
      currency,
    }));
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
    winnerUserId: string | null;
    participants: Array<{ userId: string; stakeAcceptedAt: Date | null }>;
  },
): Promise<void> {
  if (competition.stakeType === 'XP_ONLY' || !competition.winnerUserId) return;

  const winnerId = competition.winnerUserId;
  const lines = computeMoneySettlement(competition);

  for (const p of competition.participants) {
    if (p.userId === winnerId) {
      const body =
        competition.stakeType === 'MONEY'
          ? `You won "${competition.name}". ${lines.length} player(s) owe you ${competition.stakeAmount} ${competition.stakeCurrency ?? 'EUR'} each — settle outside the app.`
          : `You won "${competition.name}"! Prize: ${competition.prizeText ?? 'bragging rights'}.`;
      await createNotification(db, {
        userId: p.userId,
        type: 'STAKE_WON',
        title: 'You won!',
        body,
        data: { competitionId: competition.id },
      });
    } else {
      const body =
        competition.stakeType === 'MONEY'
          ? p.stakeAcceptedAt
            ? `You lost "${competition.name}". Pay the winner ${competition.stakeAmount} ${competition.stakeCurrency ?? 'EUR'} outside the app.`
            : `"${competition.name}" has finished.`
          : `You lost "${competition.name}". Penalty: ${competition.penaltyText ?? 'none set'}.`;
      await createNotification(db, {
        userId: p.userId,
        type: 'STAKE_LOST',
        title: 'Challenge settled',
        body,
        data: { competitionId: competition.id },
      });
    }
  }
}
