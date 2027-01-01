import type { PrismaClient, User } from '@prisma/client';
import { refreshBounds, zoneFor } from './calendar-service.js';
import { addDays, dateIn, isZone } from './day-service.js';

/** Keeps the zone the player's phone says it is in; anything but a real zone name is ignored. */
export async function recordTimezone(
  prisma: PrismaClient,
  user: User,
  header: unknown,
  now = new Date(),
): Promise<User> {
  if (!isZone(header) || header === user.timezone) return user;

  const playing = await prisma.competitionParticipant.findMany({
    where: {
      userId: user.id,
      competition: { status: { in: ['UPCOMING', 'ACTIVE'] }, startDate: { not: null } },
    },
    include: { competition: true },
  });
  for (const p of playing) {
    const { startDate, endDate } = p.competition;
    const oldToday = dateIn(now, zoneFor(p.competition, user.timezone));
    const newToday = dateIn(now, header);
    const yesterday = addDays(oldToday, -1);
    // Flying east: dates jumped over in the air are nobody's fault.
    const skipped = new Set(p.skippedDates);
    for (let d = addDays(oldToday, 1); d < newToday && d <= endDate!; d = addDays(d, 1)) {
      if (d >= startDate!) skipped.add(d);
    }
    await prisma.competitionParticipant.update({
      where: { competitionId_userId: { competitionId: p.competitionId, userId: user.id } },
      data: {
        closedThrough: p.closedThrough && p.closedThrough > yesterday ? p.closedThrough : yesterday,
        skippedDates: [...skipped],
      },
    });
  }

  const updated = await prisma.user.update({ where: { id: user.id }, data: { timezone: header } });
  for (const p of playing) await refreshBounds(prisma, p.competitionId, now);
  return updated;
}
