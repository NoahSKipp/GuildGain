import type { Competition, GuildPost, MetricType, Prisma, PrismaClient } from '@prisma/client';
import { logMatchesExercise, parseRulesConfig } from './rules-engine.js';

export interface Total {
  metricType: MetricType;
  value: number;
}

export interface DaySession {
  id: string;
  metricType: MetricType;
  value: number;
  recordedAt: string;
}

/** What a post needs from its challenge. Stored on the post if the challenge is deleted. */
interface Day {
  competition: { id: string; name: string; unitLabel: string | null };
  sessions: DaySession[];
}

type Db = PrismaClient | Prisma.TransactionClient;

/**
 * The member's sessions on one local day that count towards a challenge,
 * using the same matching rules as the leaderboard. Oldest first.
 */
export async function getDaySessions(
  prisma: Db,
  userId: string,
  competition: Competition,
  dayStart: Date,
  dayEnd: Date,
): Promise<DaySession[]> {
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

  const counted = logs.filter((log) => {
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
  return counted.map((log) => ({
    id: log.id,
    metricType: log.metricType,
    value: log.value,
    recordedAt: log.recordedAt.toISOString(),
  }));
}

export function sumByMetric(logs: DaySession[]): Total[] {
  const sums = new Map<MetricType, number>();
  for (const log of logs) sums.set(log.metricType, (sums.get(log.metricType) ?? 0) + log.value);
  return [...sums].map(([metricType, value]) => ({
    metricType,
    value: Math.round(value * 1000) / 1000,
  }));
}

async function liveDay(prisma: Db, post: GuildPost, competition: Competition): Promise<Day> {
  return {
    competition: { id: competition.id, name: competition.name, unitLabel: competition.unitLabel },
    sessions: await getDaySessions(prisma, post.authorId, competition, post.dayStart!, post.dayEnd!),
  };
}

export const personSelect = {
  id: true,
  displayName: true,
  username: true,
  avatarUrl: true,
} as const;

/** How many likers a post names before "and N others". */
const NAMED_LIKERS = 2;

/** A post's likes as one viewer sees them: the viewer is named first, then the latest. */
export async function likeSummary(prisma: PrismaClient, postId: string, viewerId: string) {
  const include = { user: { select: personSelect } };
  const [likeCount, mine, others] = await Promise.all([
    prisma.postLike.count({ where: { postId } }),
    prisma.postLike.findUnique({ where: { postId_userId: { postId, userId: viewerId } }, include }),
    prisma.postLike.findMany({
      where: { postId, userId: { not: viewerId } },
      orderBy: { createdAt: 'desc' },
      take: NAMED_LIKERS,
      include,
    }),
  ]);
  const named = mine ? [mine, ...others] : others;
  return {
    likeCount,
    likedByMe: !!mine,
    topLikers: named.slice(0, NAMED_LIKERS).map((like) => like.user),
  };
}

/** The feed representation of a daily post. Totals are computed now, not stored. */
async function toFeedPost(prisma: PrismaClient, post: GuildPost, day: Day, viewerId: string) {
  const [author, guild, likes, commentCount] = await Promise.all([
    prisma.user.findUniqueOrThrow({ where: { id: post.authorId }, select: personSelect }),
    prisma.guild.findUniqueOrThrow({ where: { id: post.guildId }, select: { id: true, name: true } }),
    likeSummary(prisma, post.id, viewerId),
    prisma.postComment.count({ where: { postId: post.id } }),
  ]);
  return {
    id: post.id,
    author,
    guild,
    competition: day.competition,
    localDate: post.localDate!,
    createdAt: post.createdAt.toISOString(),
    text: post.text,
    imageUrl: post.imageUrl,
    sessionCount: day.sessions.length,
    // Oldest first, for the per-session bars on the feed.
    sessionAmounts: day.sessions.map(({ metricType, value }) => ({ metricType, value })),
    totals: sumByMetric(day.sessions),
    ...likes,
    commentCount,
  };
}

/** A daily post with its sessions, or null when there are none left to show. */
export async function loadDailyPost(prisma: PrismaClient, post: GuildPost, viewerId: string) {
  const competition = post.competitionId
    ? await prisma.competition.findUnique({ where: { id: post.competitionId } })
    : null;
  const day = competition
    ? await liveDay(prisma, post, competition)
    : (post.snapshot as unknown as Day | null);
  if (!day || day.sessions.length === 0) return null;
  return { view: await toFeedPost(prisma, post, day, viewerId), sessions: day.sessions };
}

/** Call before deleting a challenge, so its posts stay in the feed. */
export async function preserveDailyPosts(prisma: Db, competition: Competition): Promise<void> {
  const posts = await prisma.guildPost.findMany({
    where: { competitionId: competition.id, localDate: { not: null } },
  });
  for (const post of posts) {
    const day = await liveDay(prisma, post, competition);
    await prisma.guildPost.update({
      where: { id: post.id },
      data: { snapshot: day as unknown as Prisma.InputJsonValue },
    });
  }
}
