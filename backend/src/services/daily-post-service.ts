import {
  Prisma,
  type ActivityLog,
  type Competition,
  type GuildPost,
  type MetricType,
  type PrismaClient,
} from '@prisma/client';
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
    where: dayFilter(userId, competition.id, dayStart, dayEnd),
    orderBy: { recordedAt: 'asc' },
  });
  return countedSessions(logs, competition);
}

/** A member's logs on one day that could count towards a challenge. */
function dayFilter(userId: string, competitionId: string, dayStart: Date, dayEnd: Date) {
  return {
    userId,
    recordedAt: { gte: dayStart, lt: dayEnd },
    OR: [{ competitionId: null }, { competitionId }],
  };
}

function countedSessions(logs: ActivityLog[], competition: Competition): DaySession[] {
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

type Person = Prisma.UserGetPayload<{ select: typeof personSelect }>;

interface Likes {
  likeCount: number;
  likedByMe: boolean;
  topLikers: Person[];
}

/** Each post's likes as one viewer sees them: the viewer is named first, then the latest. */
async function likeSummaries(
  prisma: PrismaClient,
  postIds: string[],
  viewerId: string,
): Promise<Map<string, Likes>> {
  const [counts, mine, latest] = await Promise.all([
    prisma.postLike.groupBy({ by: ['postId'], where: { postId: { in: postIds } }, _count: true }),
    prisma.postLike.findMany({
      where: { postId: { in: postIds }, userId: viewerId },
      select: { postId: true },
    }),
    // The newest few per post. Prisma's own `take` cannot limit per group.
    prisma.$queryRaw<{ postId: string; userId: string }[]>`
      SELECT post_id AS "postId", user_id AS "userId" FROM (
        SELECT post_id, user_id,
               row_number() OVER (PARTITION BY post_id ORDER BY created_at DESC) AS place
        FROM post_likes
        WHERE post_id IN (${Prisma.join(postIds.map((id) => Prisma.sql`${id}::uuid`))})
          AND user_id <> ${viewerId}::uuid
      ) ranked
      WHERE place <= ${NAMED_LIKERS}
      ORDER BY post_id, place`,
  ]);
  const liked = new Set(mine.map((like) => like.postId));
  const named = new Map<string, string[]>(
    postIds.map((id) => [id, liked.has(id) ? [viewerId] : []]),
  );
  for (const like of latest) named.get(like.postId)!.push(like.userId);
  const people = await findPeople(prisma, [...named.values()].flat());
  const count = new Map(counts.map((row) => [row.postId, row._count]));
  return new Map(
    postIds.map((id) => [
      id,
      {
        likeCount: count.get(id) ?? 0,
        likedByMe: liked.has(id),
        topLikers: named
          .get(id)!
          .slice(0, NAMED_LIKERS)
          .map((userId) => people.get(userId)!),
      },
    ]),
  );
}

export async function likeSummary(prisma: PrismaClient, postId: string, viewerId: string) {
  return (await likeSummaries(prisma, [postId], viewerId)).get(postId)!;
}

async function findPeople(prisma: PrismaClient, ids: string[]) {
  const users = await prisma.user.findMany({
    where: { id: { in: [...new Set(ids)] } },
    select: personSelect,
  });
  return new Map(users.map((user) => [user.id, user]));
}

/** Each post's challenge and sessions, from two queries however many posts there are. */
async function loadDays(prisma: PrismaClient, posts: GuildPost[]): Promise<(Day | null)[]> {
  const ids = posts.flatMap((post) => (post.competitionId ? [post.competitionId] : []));
  const competitions = new Map(
    (await prisma.competition.findMany({ where: { id: { in: ids } } })).map((c) => [c.id, c]),
  );
  const live = posts.filter((post) => competitions.has(post.competitionId ?? ''));
  const logs = live.length
    ? await prisma.activityLog.findMany({
        where: {
          OR: live.map((post) =>
            dayFilter(post.authorId, post.competitionId!, post.dayStart!, post.dayEnd!),
          ),
        },
        orderBy: { recordedAt: 'asc' },
      })
    : [];

  return posts.map((post) => {
    const competition = competitions.get(post.competitionId ?? '');
    // A deleted challenge left its day behind on the post.
    if (!competition) return post.snapshot as unknown as Day | null;
    const ofThatDay = logs.filter(
      (log) =>
        log.userId === post.authorId &&
        log.recordedAt >= post.dayStart! &&
        log.recordedAt < post.dayEnd! &&
        (log.competitionId === null || log.competitionId === competition.id),
    );
    return {
      competition: { id: competition.id, name: competition.name, unitLabel: competition.unitLabel },
      sessions: countedSessions(ofThatDay, competition),
    };
  });
}

/**
 * Daily posts as the feed shows them, in the order given. Totals are computed now, not stored.
 * A post with no sessions left to show comes back as null. Query count does not grow with posts.
 */
export async function loadDailyPosts(prisma: PrismaClient, posts: GuildPost[], viewerId: string) {
  if (posts.length === 0) return [];
  const postIds = posts.map((post) => post.id);
  const [days, authors, guilds, likes, comments] = await Promise.all([
    loadDays(prisma, posts),
    findPeople(
      prisma,
      posts.map((post) => post.authorId),
    ),
    prisma.guild.findMany({
      where: { id: { in: posts.map((post) => post.guildId) } },
      select: { id: true, name: true },
    }),
    likeSummaries(prisma, postIds, viewerId),
    prisma.postComment.groupBy({ by: ['postId'], where: { postId: { in: postIds } }, _count: true }),
  ]);
  const guildById = new Map(guilds.map((guild) => [guild.id, guild]));
  const commentCount = new Map(comments.map((row) => [row.postId, row._count]));

  return posts.map((post, index) => {
    const day = days[index];
    if (!day || day.sessions.length === 0) return null;
    const view = {
      id: post.id,
      author: authors.get(post.authorId)!,
      guild: guildById.get(post.guildId)!,
      competition: day.competition,
      localDate: post.localDate!,
      createdAt: post.createdAt.toISOString(),
      text: post.text,
      imageUrl: post.imageUrl,
      sessionCount: day.sessions.length,
      totals: sumByMetric(day.sessions),
      // Oldest first, for the per-session bars on the feed.
      sessionAmounts: day.sessions.map(({ metricType, value }) => ({ metricType, value })),
      ...likes.get(post.id)!,
      commentCount: commentCount.get(post.id) ?? 0,
    };
    return { view, sessions: day.sessions };
  });
}

export async function loadDailyPost(prisma: PrismaClient, post: GuildPost, viewerId: string) {
  return (await loadDailyPosts(prisma, [post], viewerId))[0]!;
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
