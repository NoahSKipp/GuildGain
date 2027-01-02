import type { PrismaClient, User } from '@prisma/client';
import { missedBeforeJoining, refreshBounds, seatJoinedFrom, stampLogDates } from './calendar-service.js';
import { addDays, dateIn, isZone } from './day-service.js';
import { bridgeStreak } from './streak-service.js';

/**
 * Dates that went by between the last one the phone reported from and today where it is now,
 * without having closed where it was: nobody could have played them.
 */
function jumpedDates(user: User, zone: string, now: Date): string[] {
  const oldToday = dateIn(now, user.timezone!);
  const unseen = user.lastSeenDate ? addDays(user.lastSeenDate, 1) : addDays(oldToday, 1);
  const newToday = dateIn(now, zone);
  const dates: string[] = [];
  for (let d = unseen > oldToday ? unseen : oldToday; d < newToday; d = addDays(d, 1)) dates.push(d);
  return dates;
}

/** Keeps the zone the player's phone says it is in; anything but a real zone name is ignored. */
export async function recordTimezone(
  prisma: PrismaClient,
  user: User,
  header: unknown,
  now = new Date(),
): Promise<User> {
  if (!isZone(header)) return user;
  const today = dateIn(now, header);
  const seen = user.lastSeenDate && user.lastSeenDate > today ? user.lastSeenDate : today;
  if (header === user.timezone) {
    if (seen === user.lastSeenDate) return user;
    return prisma.user.update({ where: { id: user.id }, data: { lastSeenDate: seen } });
  }

  const playing = await prisma.competitionParticipant.findMany({
    where: {
      userId: user.id,
      competition: { status: { in: ['UPCOMING', 'ACTIVE'] }, startDate: { not: null } },
    },
    include: { competition: true },
  });
  // A first report says where they are, not where they have been.
  const jumped = user.timezone ? jumpedDates(user, header, now) : [];
  for (const p of playing) {
    const c = p.competition;
    let data: { closedThrough?: string; skippedDates: string[] };
    if (user.timezone) {
      const yesterday = addDays(dateIn(now, user.timezone), -1);
      data = {
        closedThrough: p.closedThrough && p.closedThrough > yesterday ? p.closedThrough : yesterday,
        skippedDates: [...new Set([...p.skippedDates, ...jumped.filter((d) => d >= c.startDate! && d <= c.endDate!)])],
      };
    } else {
      // Which dates were over when they joined was guessed from the challenge's zone; work it out again.
      data = { skippedDates: missedBeforeJoining(c, header, seatJoinedFrom(c, p)) };
    }
    await prisma.competitionParticipant.update({
      where: { competitionId_userId: { competitionId: p.competitionId, userId: user.id } },
      data,
    });
  }
  if (!user.timezone && playing.length > 0) {
    const first = Math.min(...playing.map((p) => p.competition.startTime.getTime()));
    await stampLogDates(prisma, user.id, header, new Date(first));
  }
  await bridgeStreak(prisma, user.id, jumped);

  const updated = await prisma.user.update({
    where: { id: user.id },
    data: { timezone: header, lastSeenDate: seen },
  });
  for (const p of playing) await refreshBounds(prisma, p.competitionId, now);
  return updated;
}
