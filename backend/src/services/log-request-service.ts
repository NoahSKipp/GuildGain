import type { LogRequest, MetricType, Prisma, PrismaClient } from '@prisma/client';
import type { Redis } from 'ioredis';
import { zoneFor } from './calendar-service.js';
import { recalculateParticipantProgress } from './competition-service.js';
import { dateIn } from './day-service.js';
import { createNotification } from './stakes.js';
import { recordLateStreak } from './streak-service.js';

type Db = PrismaClient | Prisma.TransactionClient;

interface Dated {
  startDate: string | null;
  rulesConfig: unknown;
}

/** The zone a player's dates turn over in: their phone's, else the challenge's. */
export const playerZone = (userTimezone: string | null, competition: Dated): string =>
  userTimezone ?? zoneFor(competition, null);

/** The other members of a guild, who decide on a late entry. */
export async function votersFor(db: Db, guildId: string, userId: string): Promise<string[]> {
  const members = await db.guildMember.findMany({
    where: { guildId, userId: { not: userId } },
    select: { userId: true },
  });
  return members.map((m) => m.userId);
}

/**
 * Whether a manual entry is for a day that is over and would count in a guild challenge with
 * others in it, and so needs their approval first.
 */
export async function needsApproval(
  db: Db,
  input: {
    userId: string;
    userTimezone: string | null;
    competitionId: string | null;
    metricType: MetricType;
    recordedAt: Date;
    now?: Date;
  },
): Promise<boolean> {
  const now = input.now ?? new Date();
  const challenges = await db.competition.findMany({
    where: {
      guild: { members: { some: { userId: { not: input.userId } } } },
      participants: { some: { userId: input.userId } },
      OR: [{ status: 'ACTIVE' }, { tiebreaker: { phase: 'PLAY' } }],
      // An entry for one challenge counts there only; one for none counts wherever the metric does.
      AND: input.competitionId
        ? [{ id: input.competitionId }]
        : [{ OR: [{ metricType: input.metricType }, { winCondition: 'MULTI_METRIC_POINTS' }] }],
    },
    select: { startDate: true, rulesConfig: true },
  });
  return challenges.some((c) => {
    const zone = playerZone(input.userTimezone, c);
    return dateIn(input.recordedAt, zone) < dateIn(now, zone);
  });
}

/** Adds an approved entry to the log, as if it had been made on its day. */
export async function applyLogRequest(
  prisma: PrismaClient,
  redis: Redis | null,
  request: LogRequest,
): Promise<void> {
  const externalRecordId = `manual:late:${request.id}`;
  await prisma.activityLog.upsert({
    where: { userId_externalRecordId: { userId: request.userId, externalRecordId } },
    create: {
      userId: request.userId,
      competitionId: request.competitionId,
      source: 'MANUAL',
      externalRecordId,
      metricType: request.metricType,
      value: request.value,
      metadata: request.metadata ?? {},
      recordedAt: request.recordedAt,
      localDate: request.localDate,
    },
    update: {},
  });
  await recordLateStreak(prisma, request.userId, request.localDate);
  await recalculateParticipantProgress(prisma, redis, request.userId, [request.metricType]);
}

/** Decides every request past its closing time: all remaining voters must have approved. */
export async function closeDueLogRequests(
  prisma: PrismaClient,
  redis: Redis | null,
  now = new Date(),
): Promise<number> {
  const due = await prisma.logRequest.findMany({
    where: { status: 'PENDING', closesAt: { lte: now } },
    include: { votes: true, competition: { select: { name: true, guildId: true } } },
  });

  let closed = 0;
  for (const request of due) {
    const guildId = request.competition.guildId!;
    // Someone who has since left the guild is no longer waited for.
    const members = new Set(await votersFor(prisma, guildId, request.userId));
    const voters = request.voterIds.filter((id) => members.has(id));
    const approved = voters.every((id) => request.votes.some((v) => v.userId === id && v.approve));
    const status = approved ? 'APPROVED' : 'REJECTED';

    const claimed = await prisma.logRequest.updateMany({
      where: { id: request.id, status: 'PENDING' },
      data: { status },
    });
    if (claimed.count === 0) continue;
    if (approved) {
      try {
        await applyLogRequest(prisma, redis, request);
      } catch (error) {
        // Left pending so that the next sweep tries again.
        await prisma.logRequest.update({ where: { id: request.id }, data: { status: 'PENDING' } });
        throw error;
      }
    }
    await createNotification(prisma, {
      userId: request.userId,
      type: 'LOG_RESULT',
      title: approved ? 'Your entry was approved' : 'Your entry was not approved',
      body: approved
        ? `${request.competition.name}: it now counts for yesterday.`
        : `${request.competition.name}: nothing was added.`,
      data: { requestId: request.id, guildId },
    });
    closed++;
  }
  return closed;
}
