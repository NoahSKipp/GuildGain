import type { PrismaClient } from '@prisma/client';
import { addDays, dateIn } from './day-service.js';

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

/** Dates nobody could have logged on, such as ones spent in the air, do not break the streak. */
export async function bridgeStreak(
  prisma: PrismaClient,
  userId: string,
  dates: readonly string[],
): Promise<void> {
  if (dates.length === 0) return;
  const user = await prisma.user.findUnique({ where: { id: userId }, select: { lastActivityDate: true } });
  if (!user?.lastActivityDate) return;
  const last = toUtcDayKey(user.lastActivityDate);
  const end = dates[dates.length - 1]!;
  if (last < addDays(dates[0]!, -1) || last >= end) return;
  await prisma.user.update({ where: { id: userId }, data: { lastActivityDate: new Date(end) } });
}

/**
 * A day approved after the fact. A later day may already have been logged, which restarted the
 * count, so the run of logged days ending on the latest one is counted again.
 */
export async function recordLateStreak(
  prisma: PrismaClient,
  userId: string,
  dateKey: string,
): Promise<void> {
  const user = await prisma.user.findUnique({
    where: { id: userId },
    select: { currentStreak: true, longestStreak: true, lastActivityDate: true },
  });
  if (!user) return;
  if (!user.lastActivityDate || dateKey > toUtcDayKey(user.lastActivityDate)) {
    await recordActivityStreak(prisma, userId, dateKey);
    return;
  }
  const last = toUtcDayKey(user.lastActivityDate);
  const logs = await prisma.activityLog.findMany({
    where: { userId, recordedAt: { gte: new Date(Date.parse(last) - 366 * 86_400_000) } },
    select: { localDate: true, recordedAt: true },
  });
  const logged = new Set(logs.map((l) => l.localDate ?? toUtcDayKey(l.recordedAt)));
  let run = 0;
  while (logged.has(addDays(last, -run))) run++;
  if (run <= user.currentStreak) return;
  await prisma.user.update({
    where: { id: userId },
    data: { currentStreak: run, longestStreak: Math.max(run, user.longestStreak) },
  });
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
