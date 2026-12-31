import type { ActivityLog, Competition, GuildPost, MetricType, PrismaClient } from '@prisma/client';
import { logMatchesExercise, parseRulesConfig } from './rules-engine.js';

export interface Total {
  metricType: MetricType;
  value: number;
}

/**
 * The member's sessions on one local day that count towards a challenge,
 * using the same matching rules as the leaderboard. Oldest first.
 */
export async function getDaySessions(
  prisma: PrismaClient,
  userId: string,
  competition: Competition,
  dayStart: Date,
  dayEnd: Date,
): Promise<ActivityLog[]> {
  const logs = await prisma.activityLog.findMany({
    where: {
      userId,
      recordedAt: { gte: dayStart, lt: dayEnd },
      OR: [{ competitionId: null }, { competitionId: competition.id }],
    },
    orderBy: { recordedAt: 'asc' },
  });
  const rules = parseRulesConfig(competition.rulesConfig);
  const weights =
    competition.winCondition === 'MULTI_METRIC_POINTS' ? (rules?.metricWeights ?? []) : [];

  return logs.filter((log) => {
    if (log.recordedAt < competition.startTime || log.recordedAt > competition.endTime) return false;
    if (weights.length > 0) {
      return weights.some(
        (w) =>
          w.metricType === log.metricType &&
          logMatchesExercise(log, w.exerciseFilter, competition.id),
      );
    }
    return (
      log.metricType === competition.metricType &&
      logMatchesExercise(log, rules?.exerciseFilter, competition.id)
    );
  });
}

export function sumByMetric(logs: ActivityLog[]): Total[] {
  const sums = new Map<MetricType, number>();
  for (const log of logs) sums.set(log.metricType, (sums.get(log.metricType) ?? 0) + log.value);
  return [...sums].map(([metricType, value]) => ({
    metricType,
    value: Math.round(value * 1000) / 1000,
  }));
}

/** The feed representation of a daily post. Totals are computed now, not stored. */
export async function toFeedPost(prisma: PrismaClient, post: GuildPost, competition: Competition) {
  const [author, guild, sessions] = await Promise.all([
    prisma.user.findUniqueOrThrow({
      where: { id: post.authorId },
      select: { id: true, displayName: true, username: true, avatarUrl: true },
    }),
    prisma.guild.findUniqueOrThrow({ where: { id: post.guildId }, select: { id: true, name: true } }),
    getDaySessions(prisma, post.authorId, competition, post.dayStart!, post.dayEnd!),
  ]);
  return {
    id: post.id,
    author,
    guild,
    competition: { id: competition.id, name: competition.name, unitLabel: competition.unitLabel },
    localDate: post.localDate!,
    createdAt: post.createdAt.toISOString(),
    text: post.text,
    imageUrl: post.imageUrl,
    sessionCount: sessions.length,
    totals: sumByMetric(sessions),
  };
}

/** A daily post ready to show, or null if its challenge or all of its sessions are gone. */
export async function loadFeedPost(prisma: PrismaClient, post: GuildPost) {
  const competition = post.competitionId
    ? await prisma.competition.findUnique({ where: { id: post.competitionId } })
    : null;
  if (!competition) return null;
  const view = await toFeedPost(prisma, post, competition);
  return view.sessionCount > 0 ? view : null;
}
