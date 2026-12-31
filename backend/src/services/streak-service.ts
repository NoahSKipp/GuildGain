import type { PrismaClient } from '@prisma/client';

function toUtcDayKey(date: Date): string {
  return date.toISOString().slice(0, 10);
}

function diffUtcDays(older: Date, newer: Date): number {
  const olderUtc = Date.UTC(older.getUTCFullYear(), older.getUTCMonth(), older.getUTCDate());
  const newerUtc = Date.UTC(newer.getUTCFullYear(), newer.getUTCMonth(), newer.getUTCDate());
  return Math.floor((newerUtc - olderUtc) / 86_400_000);
}

/** The stored count only moves on a new log, so a missed day has to be applied when reading it. */
export function liveStreak(
  user: { currentStreak: number; lastActivityDate: Date | null },
  now = new Date(),
): number {
  if (!user.lastActivityDate || diffUtcDays(user.lastActivityDate, now) > 1) return 0;
  return user.currentStreak;
}

export async function recordActivityStreak(
  prisma: PrismaClient,
  userId: string,
  activityTimestamp: Date,
): Promise<void> {
  const user = await prisma.user.findUnique({
    where: { id: userId },
    select: { currentStreak: true, longestStreak: true, lastActivityDate: true },
  });
  if (!user) return;

  if (!user.lastActivityDate) {
    await prisma.user.update({
      where: { id: userId },
      data: {
        currentStreak: 1,
        longestStreak: Math.max(1, user.longestStreak),
        lastActivityDate: activityTimestamp,
      },
    });
    return;
  }

  // Ignore backdated records earlier than current lastActivityDate
  if (toUtcDayKey(activityTimestamp) === toUtcDayKey(user.lastActivityDate)) {
    return;
  }
  const dayGap = diffUtcDays(user.lastActivityDate, activityTimestamp);
  if (dayGap < 0) {
    return;
  }

  const nextStreak = dayGap === 1 ? user.currentStreak + 1 : 1;
  await prisma.user.update({
    where: { id: userId },
    data: {
      currentStreak: nextStreak,
      longestStreak: Math.max(nextStreak, user.longestStreak),
      lastActivityDate: activityTimestamp,
    },
  });
}
