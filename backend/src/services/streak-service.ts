import type { PrismaClient } from '@prisma/client';
import { dateIn } from './day-service.js';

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
  user: { currentStreak: number; lastActivityDate: Date | null; timezone: string | null },
  now = new Date(),
): number {
  // The activity date is the player's own, so it is compared with their today.
  const today = new Date(dateIn(now, user.timezone ?? 'UTC'));
  if (!user.lastActivityDate || diffUtcDays(user.lastActivityDate, today) > 1) return 0;
  return user.currentStreak;
}

export async function recordActivityStreak(
  prisma: PrismaClient,
  userId: string,
  dateKey: string,
): Promise<void> {
  const activityDate = new Date(dateKey);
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
        lastActivityDate: activityDate,
      },
    });
    return;
  }

  // Ignore backdated records earlier than current lastActivityDate
  if (dateKey === toUtcDayKey(user.lastActivityDate)) {
    return;
  }
  const dayGap = diffUtcDays(user.lastActivityDate, activityDate);
  if (dayGap < 0) {
    return;
  }

  const nextStreak = dayGap === 1 ? user.currentStreak + 1 : 1;
  await prisma.user.update({
    where: { id: userId },
    data: {
      currentStreak: nextStreak,
      longestStreak: Math.max(nextStreak, user.longestStreak),
      lastActivityDate: activityDate,
    },
  });
}
