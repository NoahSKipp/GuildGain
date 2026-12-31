import type { ActivityLog, Competition, GuildRoast, PrismaClient, User } from '@prisma/client';
import { countedSessions, dayGoal, personSelect, type Goal } from './daily-post-service.js';
import {
  evaluateParticipantLogs,
  generatePeriodSchedule,
  parseRulesConfig,
} from './rules-engine.js';
import { normalizeUserPreferences } from './user-preferences.js';

export interface DayWindow {
  localDate: string;
  dayStart: Date;
  dayEnd: Date;
}

type Status = 'DONE' | 'SHORT' | 'NONE';
type Tag = 'FIRST_IN' | 'CUTTING_IT_CLOSE' | 'ONE_GO';
type Person = Pick<User, 'id' | 'displayName' | 'username' | 'avatarUrl'>;

interface Member {
  user: Person;
  status: Status;
  total: number;
  /** A null time marks a daily total, which has no real time of day. */
  sessions: Array<{ value: number; recordedAt: string | null }>;
  tags: Tag[];
  roasts: Roast[];
}

export interface Roast {
  id: string;
  author: Person;
  text: string;
  createdAt: string;
  canDelete: boolean;
}

interface Challenge {
  id: string;
  name: string;
  unitLabel: string | null;
  sportCategory: string;
  metricType: string;
  goal: Goal | null;
  members: Member[];
}

const HOUR = 3_600_000;
/** How many days back a streak is counted, the recap's own day included. */
const STREAK_DAYS = 30;
const DAILY_TOTAL = /^hc:(day|agg):/;

type Entrant = { joinedAt: Date; goalCompletedAt: Date | null; user: Person };
type Entered = Competition & { participants: Entrant[] };

/** Everything needed to work out any day in a range, loaded once. */
interface History {
  competitions: Entered[];
  logsByUser: Map<string, ActivityLog[]>;
}

async function loadHistory(prisma: PrismaClient, guildId: string, from: Date, to: Date): Promise<History> {
  const competitions = await prisma.competition.findMany({
    where: { guildId, status: { not: 'CANCELLED' }, startTime: { lt: to }, endTime: { gt: from } },
    include: {
      participants: {
        where: { user: { guildMemberships: { some: { guildId } } } },
        select: { joinedAt: true, goalCompletedAt: true, user: { select: personSelect } },
      },
    },
    orderBy: [{ startTime: 'asc' }, { id: 'asc' }],
  });
  const userIds = [...new Set(competitions.flatMap((c) => c.participants.map((p) => p.user.id)))];
  // Knock-outs depend on every log since a challenge began, not just those in the range.
  const earliest = competitions.reduce((min, c) => (c.startTime < min ? c.startTime : min), from);
  const logs = userIds.length
    ? await prisma.activityLog.findMany({
        where: { userId: { in: userIds }, recordedAt: { gte: earliest, lt: to } },
        orderBy: { recordedAt: 'asc' },
      })
    : [];
  const logsByUser = new Map<string, ActivityLog[]>();
  for (const log of logs) {
    const list = logsByUser.get(log.userId);
    if (list) list.push(log);
    else logsByUser.set(log.userId, [log]);
  }
  return { competitions, logsByUser };
}

function isRestDay(competition: Competition, localDate: string): boolean {
  const rules = parseRulesConfig(competition.rulesConfig);
  if (rules?.cadence !== 'DAILY' || !rules.activeDaysOfWeek?.length) return false;
  return !generatePeriodSchedule(
    competition.startTime,
    competition.endTime,
    rules,
    competition.targetValue,
  ).some((p) => p.startDateKey === localDate);
}

/** A challenge settled early, such as a race that has been won, ends there. */
function endOf({ endTime, settledAt }: Competition): Date {
  return settledAt && settledAt < endTime ? settledAt : endTime;
}

/** A weekend day can be worth more or less towards a daily quota, as on the leaderboard. */
function weekendFactor(competition: Competition, localDate: string): number {
  const multiplier = parseRulesConfig(competition.rulesConfig)?.weekendMultiplier;
  const weekend = [0, 6].includes(new Date(localDate).getUTCDay());
  return weekend && multiplier ? multiplier : 1;
}

function isKnockedOut(competition: Competition, logs: ActivityLog[], noon: Date): boolean {
  const rules = parseRulesConfig(competition.rulesConfig);
  if (competition.winCondition !== 'LAST_STANDING' && !rules?.eliminateOnMiss) return false;
  return evaluateParticipantLogs({
    logs,
    competitionId: competition.id,
    metricType: competition.metricType,
    winCondition: competition.winCondition,
    targetValue: competition.targetValue,
    startTime: competition.startTime,
    endTime: competition.endTime,
    rules,
    now: noon,
  }).isEliminated;
}

function memberDay(
  competition: Competition,
  user: Person,
  logs: ActivityLog[],
  goal: Goal | null,
  window: DayWindow,
): Member {
  const onDay = logs.filter(
    (l) =>
      l.recordedAt >= window.dayStart &&
      l.recordedAt < window.dayEnd &&
      (l.competitionId == null || l.competitionId === competition.id),
  );
  const records = new Map(onDay.map((l) => [l.id, l.externalRecordId]));
  const counted = countedSessions(onDay, competition).map((s) => ({
    amount: s.points ?? s.value,
    recordedAt: DAILY_TOTAL.test(records.get(s.id)!) ? null : s.recordedAt,
  }));
  const total = Math.round(counted.reduce((sum, s) => sum + s.amount, 0) * 1000) / 1000;
  // Dividing the goal is the same as multiplying what was logged.
  const daily =
    goal?.period === 'DAY' ? goal.value / weekendFactor(competition, window.localDate) : null;
  const status: Status =
    counted.length === 0 ? 'NONE' : daily != null && total < daily ? 'SHORT' : 'DONE';

  const tags: Tag[] = [];
  if (daily != null && status === 'DONE') {
    let running = counted.reduce((sum, s) => sum + (s.recordedAt == null ? s.amount : 0), 0);
    for (const s of counted) {
      if (running >= daily) break;
      if (s.recordedAt == null) continue;
      running += s.amount;
      if (running >= daily && Date.parse(s.recordedAt) - window.dayStart.getTime() >= 21 * HOUR) {
        tags.push('CUTTING_IT_CLOSE');
      }
    }
  }
  if (status === 'DONE' && counted.length === 1 && counted[0]!.recordedAt != null) tags.push('ONE_GO');

  return {
    user,
    status,
    total,
    sessions: counted.map((s) => ({ value: s.amount, recordedAt: s.recordedAt })),
    tags,
    roasts: [],
  };
}

/** The first timed session of each member; the earliest of them was first in. */
function tagFirstIn(members: Member[]): void {
  if (members.length < 2) return;
  let first: { member: Member; at: string } | undefined;
  for (const member of members) {
    for (const { recordedAt } of member.sessions) {
      if (recordedAt != null && (!first || recordedAt < first.at)) first = { member, at: recordedAt };
    }
  }
  first?.member.tags.unshift('FIRST_IN');
}

/** Who was up for what on one local day, and how each of them did. */
function challengesOn(history: History, window: DayWindow): Challenge[] {
  const noon = new Date(window.dayStart.getTime() + 12 * HOUR);
  const challenges: Challenge[] = [];
  for (const competition of history.competitions) {
    // Like a late start, an end before midday does not make it a day of the challenge.
    if (competition.startTime >= window.dayEnd || endOf(competition) < noon) continue;
    if (isRestDay(competition, window.localDate)) continue;
    const goal = dayGoal(competition, window.localDate);
    const members: Member[] = [];
    for (const { joinedAt, goalCompletedAt, user } of competition.participants) {
      if (joinedAt > noon || competition.startTime > noon) continue;
      // Already over the line: there is nothing left for them to do.
      if (goal?.period === 'CHALLENGE' && goalCompletedAt && goalCompletedAt < window.dayStart) continue;
      const logs = history.logsByUser.get(user.id) ?? [];
      if (isKnockedOut(competition, logs, noon)) continue;
      members.push(memberDay(competition, user, logs, goal, window));
    }
    if (members.length === 0) continue;
    tagFirstIn(members);
    members.sort(
      (a, b) =>
        Number(b.status === 'DONE') - Number(a.status === 'DONE') ||
        b.total - a.total ||
        a.user.displayName.localeCompare(b.user.displayName),
    );
    const { id, name, sportCategory } = competition;
    // A points challenge adds up points, whatever its own metric and unit say.
    const points = competition.winCondition === 'MULTI_METRIC_POINTS';
    const metricType = points ? 'CUSTOM_POINTS' : competition.metricType;
    const unitLabel = points ? null : competition.unitLabel;
    challenges.push({ id, name, unitLabel, sportCategory, metricType, goal, members });
  }
  return challenges;
}

/** How many people got through everything they were listed for. */
function scoreOf(challenges: Challenge[]): { done: number; total: number } {
  const done = new Map<string, boolean>();
  for (const { members } of challenges) {
    for (const m of members) done.set(m.user.id, (done.get(m.user.id) ?? true) && m.status === 'DONE');
  }
  return { done: [...done.values()].filter(Boolean).length, total: done.size };
}

/**
 * Consecutive days on which everyone listed did it, ending on the given day, or on the
 * day before when it was missed. Days with nobody listed neither count nor break it.
 */
function streakOn(history: History, window: DayWindow): { days: number; broken: boolean } {
  let days = 0;
  let broken = false;
  for (let back = 0; back < STREAK_DAYS; back++) {
    const shift = back * 24 * HOUR;
    const score = scoreOf(
      challengesOn(history, {
        localDate: new Date(Date.parse(window.localDate) - shift).toISOString().slice(0, 10),
        dayStart: new Date(window.dayStart.getTime() - shift),
        dayEnd: new Date(window.dayEnd.getTime() - shift),
      }),
    );
    if (score.total === 0) continue;
    if (score.done === score.total) days++;
    else if (back === 0) broken = true;
    else break;
  }
  return { days, broken };
}

type StoredRoast = GuildRoast & { author: Person };

export function describeRoast(roast: StoredRoast, viewerId: string): Roast {
  return {
    id: roast.id,
    author: roast.author,
    text: roast.text,
    createdAt: roast.createdAt.toISOString(),
    canDelete: roast.authorId === viewerId || roast.targetId === viewerId,
  };
}

/** Puts each person's roasts on the days they missed; a day they turn out to have done hides them. */
async function addRoasts(
  prisma: PrismaClient,
  challenges: Challenge[],
  guildId: string,
  localDate: string,
  viewerId: string,
): Promise<void> {
  const roasts = await prisma.guildRoast.findMany({
    where: { guildId, localDate },
    include: { author: { select: personSelect } },
    orderBy: { createdAt: 'asc' },
  });
  for (const { members } of challenges) {
    for (const member of members) {
      if (member.status === 'DONE') continue;
      member.roasts = roasts
        .filter((r) => r.targetId === member.user.id)
        .map((r) => describeRoast(r, viewerId));
    }
  }
}

/** Whether this person was listed for something that day and did not get it done. */
export async function missedDay(
  prisma: PrismaClient,
  guildId: string,
  window: DayWindow,
  userId: string,
): Promise<boolean> {
  const history = await loadHistory(prisma, guildId, window.dayStart, window.dayEnd);
  return challengesOn(history, window).some((c) =>
    c.members.some((m) => m.user.id === userId && m.status !== 'DONE'),
  );
}

export async function buildRecap(
  prisma: PrismaClient,
  guildId: string,
  window: DayWindow,
  viewerId: string,
) {
  const [guild, viewer] = await Promise.all([
    prisma.guild.findUniqueOrThrow({ where: { id: guildId }, select: { id: true, name: true } }),
    prisma.user.findUniqueOrThrow({ where: { id: viewerId }, select: { preferences: true } }),
  ]);
  const hidden = !normalizeUserPreferences(viewer.preferences).showGuildBoard;
  const from = new Date(window.dayStart.getTime() - (STREAK_DAYS - 1) * 24 * HOUR);
  const history = hidden
    ? { competitions: [], logsByUser: new Map<string, ActivityLog[]>() }
    : await loadHistory(prisma, guildId, from, window.dayEnd);
  const challenges = challengesOn(history, window);
  await addRoasts(prisma, challenges, guildId, window.localDate, viewerId);
  return {
    localDate: window.localDate,
    guild,
    hidden,
    score: scoreOf(challenges),
    streak: streakOn(history, window),
    challenges,
  };
}
