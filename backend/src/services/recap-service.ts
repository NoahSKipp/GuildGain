import type { ActivityLog, Competition, GuildRoast, PrismaClient, User } from '@prisma/client';
import { countedSessions, dayGoal, personSelect, scheduleOf, type Goal } from './daily-post-service.js';
import {
  evaluateParticipantLogs,
  parseRulesConfig,
} from './rules-engine.js';
import { calendarFor, isPersonal, zoneFor, type Calendar } from './calendar-service.js';
import { addDays, offsetMinutes, startOfDate } from './day-service.js';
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
  /** Their day has not ended where they are, and it is not done yet. */
  stillGoing: boolean;
  canRoast: boolean;
  utcOffsetMinutes: number;
  dayEndsAt: string;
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
/** A missed day can be roasted until the next one is certainly over. */
export const ROAST_WINDOW_MS = 25 * HOUR;

type Entrant = {
  joinedAt: Date;
  goalCompletedAt: Date | null;
  closedThrough: string | null;
  skippedDates: string[];
  user: Person & { timezone: string | null };
};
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
        select: {
          joinedAt: true,
          goalCompletedAt: true,
          closedThrough: true,
          skippedDates: true,
          user: { select: { ...personSelect, timezone: true } },
        },
      },
    },
    orderBy: [{ startTime: 'asc' }, { id: 'asc' }],
  });
  const userIds = [...new Set(competitions.flatMap((c) => c.participants.map((p) => p.user.id)))];
  // Knock-outs depend on every log since a challenge began, not just those in the range.
  const earliest = competitions.reduce((min, c) => (c.startTime < min ? c.startTime : min), from);
  const logs = userIds.length
    ? await prisma.activityLog.findMany({
        // Logs dated within the range can carry instants a little past it.
        where: { userId: { in: userIds }, recordedAt: { gte: earliest, lt: new Date(to.getTime() + 26 * HOUR) } },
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
  return !scheduleOf(competition, rules).some((p) => p.startDateKey === localDate);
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

function isKnockedOut(
  competition: Competition,
  logs: ActivityLog[],
  noon: Date,
  calendar?: Calendar,
): boolean {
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
    calendar,
  }).isEliminated;
}

function memberDay(
  competition: Competition,
  user: Person,
  logs: ActivityLog[],
  goal: Goal | null,
  window: DayWindow,
  clock: Clock,
): Member {
  const onDay = logs.filter(
    (l) =>
      (l.localDate
        ? l.localDate === window.localDate
        : l.recordedAt >= window.dayStart && l.recordedAt < window.dayEnd) &&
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
      if (running >= daily && Date.parse(s.recordedAt) - clock.dayStart.getTime() >= 21 * HOUR) {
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
    stillGoing: clock.open && status !== 'DONE',
    canRoast: false,
    utcOffsetMinutes: clock.offset,
    dayEndsAt: clock.dayEnd.toISOString(),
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

interface Clock {
  dayStart: Date;
  dayEnd: Date;
  open: boolean;
  offset: number;
}

/** When the date starts and ends for one member; the viewer's window where their zone is unknown. */
function clockOf(zone: string | null, window: DayWindow, now: Date): Clock {
  const dayStart = zone ? startOfDate(window.localDate, zone) : window.dayStart;
  const dayEnd = zone ? startOfDate(addDays(window.localDate, 1), zone) : window.dayEnd;
  const offset = zone
    ? offsetMinutes(now, zone)
    : Math.round((Date.parse(window.localDate) - window.dayStart.getTime()) / 60_000);
  return { dayStart, dayEnd, open: now < dayEnd, offset };
}

/** Who was up for what on one local day, and how each of them did. */
function challengesOn(history: History, window: DayWindow, now: Date): Challenge[] {
  const noon = new Date(window.dayStart.getTime() + 12 * HOUR);
  const challenges: Challenge[] = [];
  for (const competition of history.competitions) {
    const personal = isPersonal(competition);
    if (personal) {
      if (window.localDate < competition.startDate! || window.localDate > competition.endDate!) continue;
      // Like a late start, an end before midday does not make it a day of the challenge.
    } else if (competition.startTime >= window.dayEnd || endOf(competition) < noon) continue;
    if (isRestDay(competition, window.localDate)) continue;
    const goal = dayGoal(competition, window.localDate);
    const members: Member[] = [];
    for (const entrant of competition.participants) {
      const { joinedAt, goalCompletedAt } = entrant;
      const { timezone, ...user } = entrant.user;
      if (entrant.skippedDates.includes(window.localDate)) continue;
      const clock = clockOf(personal ? zoneFor(competition, timezone) : timezone, window, now);
      const theirNoon = personal ? new Date(clock.dayStart.getTime() + 12 * HOUR) : noon;
      if (joinedAt > theirNoon || competition.startTime > theirNoon) continue;
      // Already over the line: there is nothing left for them to do.
      if (goal?.period === 'CHALLENGE' && goalCompletedAt && goalCompletedAt < window.dayStart) continue;
      const logs = history.logsByUser.get(user.id) ?? [];
      const calendar = personal
        ? calendarFor(competition, { closedThrough: null, skippedDates: entrant.skippedDates }, timezone, theirNoon)
        : undefined;
      if (isKnockedOut(competition, logs, theirNoon, calendar)) continue;
      if (entrant.closedThrough && entrant.closedThrough >= window.localDate) clock.open = false;
      members.push(memberDay(competition, user, logs, goal, window, clock));
    }
    if (members.length === 0) continue;
    tagFirstIn(members);
    members.sort(
      (a, b) =>
        Number(b.status === 'DONE') - Number(a.status === 'DONE') ||
        b.total - a.total ||
        a.user.username.localeCompare(b.user.username),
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

/** How many people got through everything they were listed for; those still at it wait. */
function scoreOf(challenges: Challenge[]): { done: number; total: number; pending: number } {
  const done = new Map<string, boolean>();
  const pending = new Set<string>();
  for (const { members } of challenges) {
    for (const m of members) {
      done.set(m.user.id, (done.get(m.user.id) ?? true) && m.status === 'DONE');
      if (m.stillGoing) pending.add(m.user.id);
    }
  }
  for (const id of pending) done.delete(id);
  return { done: [...done.values()].filter(Boolean).length, total: done.size, pending: pending.size };
}

/**
 * Consecutive days on which everyone listed did it, ending on the given day, or on the
 * day before when it was missed. Days with nobody listed neither count nor break it.
 */
function streakOn(history: History, window: DayWindow, now: Date): { days: number; broken: boolean } {
  let days = 0;
  let broken = false;
  for (let back = 0; back < STREAK_DAYS; back++) {
    const shift = back * 24 * HOUR;
    const score = scoreOf(
      challengesOn(history, {
        localDate: new Date(Date.parse(window.localDate) - shift).toISOString().slice(0, 10),
        dayStart: new Date(window.dayStart.getTime() - shift),
        dayEnd: new Date(window.dayEnd.getTime() - shift),
      }, now),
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
  return challengesOn(history, window, new Date()).some((c) =>
    c.members.some((m) => m.user.id === userId && m.status !== 'DONE' && !m.stillGoing),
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
  const now = new Date();
  const challenges = challengesOn(history, window, now);
  for (const { members } of challenges) {
    for (const m of members) {
      const end = Date.parse(m.dayEndsAt);
      m.canRoast =
        !m.stillGoing && m.status !== 'DONE' && m.user.id !== viewerId &&
        now.getTime() >= end && now.getTime() < end + ROAST_WINDOW_MS;
    }
  }
  await addRoasts(prisma, challenges, guildId, window.localDate, viewerId);
  return {
    localDate: window.localDate,
    guild,
    hidden,
    score: scoreOf(challenges),
    streak: streakOn(history, window, now),
    challenges,
  };
}
