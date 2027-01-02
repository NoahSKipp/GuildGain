import type { PrismaClient } from '@prisma/client';
import type { Redis } from 'ioredis';
import { missedBeforeJoining, personalDates, refreshBounds, seatJoinedFrom, stampLogDates, zoneFor } from './calendar-service.js';
import { recalculateParticipantProgress } from './competition-service.js';
import { startOfDate } from './day-service.js';
import { getDisqualificationThreshold, parseRulesConfig } from './rules-engine.js';

const DAY = 86_400_000;

/**
 * Puts running daily challenges made before players had their own days on those days.
 * Runs when the server starts and leaves a challenge alone once it has dates.
 */
export async function adoptPersonalDays(
  prisma: PrismaClient,
  redis: Redis | null,
  now = new Date(),
): Promise<number> {
  const running = await prisma.competition.findMany({
    // One already past its end is settled on the clock it ran on.
    where: { status: { in: ['UPCOMING', 'ACTIVE'] }, startDate: null, endTime: { gt: now } },
    include: { participants: { include: { user: { select: { timezone: true } } } } },
  });

  let adopted = 0;
  for (const c of running) {
    const rules = parseRulesConfig(c.rulesConfig);
    if (!rules?.timezone) continue;
    if (rules.cadence !== 'DAILY' && getDisqualificationThreshold(c.winCondition, rules) == null) continue;

    // Apps before 0.5.2 sent the chosen start date as midnight UTC, whatever the player's zone,
    // so there the date in UTC is the one that was picked.
    const pickedInUtc = c.startTime.getTime() % DAY === 0;
    const dates = personalDates(c.winCondition, c.startTime, c.endTime, pickedInUtc ? 'UTC' : rules.timezone);
    if (!dates) continue;

    const dated = { ...c, ...dates };
    const zones = c.participants.map((p) => zoneFor(dated, p.user.timezone));
    const firstMidnight = Math.min(...zones.map((zone) => startOfDate(dates.startDate, zone).getTime()));
    const startTime =
      pickedInUtc && firstMidnight < c.startTime.getTime() ? new Date(firstMidnight) : c.startTime;

    const claimed = await prisma.$transaction(async (tx) => {
      const { count } = await tx.competition.updateMany({
        where: { id: c.id, startDate: null, status: { in: ['UPCOMING', 'ACTIVE'] } },
        data: { ...dates, startTime },
      });
      if (count === 0) return false;
      for (const p of c.participants) {
        await tx.competitionParticipant.update({
          where: { competitionId_userId: { competitionId: c.id, userId: p.userId } },
          data: { skippedDates: missedBeforeJoining(dated, p.user.timezone, seatJoinedFrom(c, p)) },
        });
        // Fixed now, so that a later flight does not move what was already logged.
        if (p.user.timezone) await stampLogDates(tx, p.userId, p.user.timezone, new Date(startTime.getTime() - DAY));
      }
      return true;
    });
    if (!claimed) continue;

    await refreshBounds(prisma, c.id, now);
    for (const p of c.participants) await recalculateParticipantProgress(prisma, redis, p.userId, [c.metricType]);
    adopted++;
  }
  return adopted;
}
