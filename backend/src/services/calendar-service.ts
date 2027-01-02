import type { Prisma, PrismaClient } from '@prisma/client';
import { addDays, dateIn, offsetMinutes, startOfDate } from './day-service.js';
import { lastDateKey, parseRulesConfig } from './rules-engine.js';

/** The dates one player plays a challenge on, and the zone those dates turn over in. */
export interface Calendar {
  zone: string;
  startDate: string;
  endDate: string;
  today: string;
  skipped: ReadonlySet<string>;
}

interface Dated {
  startDate: string | null;
  endDate: string | null;
  startTime: Date;
  endTime: Date;
  rulesConfig: unknown;
}

/** Challenges with their own dates run on each player's clock; the rest on the challenge's. */
export const isPersonal = (c: { startDate: string | null }): boolean => c.startDate !== null;

export function zoneFor(
  c: { startDate: string | null; rulesConfig: unknown },
  userTimezone: string | null,
): string {
  const shared = parseRulesConfig(c.rulesConfig)?.timezone || 'UTC';
  return isPersonal(c) ? (userTimezone ?? shared) : shared;
}

export function calendarFor(
  c: Dated,
  p: { closedThrough: string | null; skippedDates: string[] },
  userTimezone: string | null,
  now = new Date(),
): Calendar {
  const zone = zoneFor(c, userTimezone);
  const today = dateIn(now, zone);
  // A date once over stays over, even after flying somewhere it is still running.
  const afterClosed = p.closedThrough ? addDays(p.closedThrough, 1) : today;
  return {
    zone,
    startDate: c.startDate ?? dateIn(c.startTime, zone),
    endDate: c.endDate ?? lastDateKey(c.startTime, c.endTime, zone),
    today: today > afterClosed ? today : afterClosed,
    skipped: new Set(p.skippedDates),
  };
}

/** The dates a new challenge runs on, or null when everyone shares its clock. */
export function personalDates(
  winCondition: string,
  startTime: Date,
  endTime: Date,
  zone: string,
): { startDate: string; endDate: string } | null {
  const hours = (endTime.getTime() - startTime.getTime()) / 3_600_000;
  if (winCondition === 'FIRST_TO_GOAL' || hours < 24) return null;
  const startDate = dateIn(startTime, zone);
  // An hour of slack: a week across a clock change is still seven days.
  return { startDate, endDate: addDays(startDate, Math.ceil((hours - 1) / 24) - 1) };
}

/** Dates of the challenge already over for someone only now being added. */
export function missedBeforeJoining(
  c: { startDate: string | null; endDate: string | null; rulesConfig: unknown },
  userTimezone: string | null,
  now = new Date(),
): string[] {
  if (!c.startDate || !c.endDate) return [];
  const today = dateIn(now, zoneFor(c, userTimezone));
  const dates: string[] = [];
  for (let d = c.startDate; d < today && d <= c.endDate; d = addDays(d, 1)) dates.push(d);
  return dates;
}

/** From when a participant could play: one added at creation from the start, others once they joined. */
export function seatJoinedFrom(c: { createdAt: Date; startTime: Date }, p: { joinedAt: Date }): Date {
  const atCreation = p.joinedAt.getTime() - c.createdAt.getTime() < 60_000;
  return atCreation && c.startTime < p.joinedAt ? c.startTime : p.joinedAt;
}

/** Fixes the date of logs made before the server kept one, going by the zone the player is in. */
export async function stampLogDates(
  db: Pick<Prisma.TransactionClient, '$executeRaw'>,
  userId: string,
  zone: string,
  since: Date,
): Promise<void> {
  await db.$executeRaw`
    UPDATE "activity_logs"
    SET "local_date" = to_char("recorded_at" AT TIME ZONE 'UTC' AT TIME ZONE ${zone}, 'YYYY-MM-DD')
    WHERE "user_id" = ${userId}::uuid AND "local_date" IS NULL AND "recorded_at" >= ${since}`;
}

/** The challenge ends when the last player's last date is over, and opens with the first's. */
export async function refreshBounds(prisma: PrismaClient, competitionId: string, now = new Date()): Promise<void> {
  const c = await prisma.competition.findUnique({
    where: { id: competitionId },
    include: { participants: { select: { user: { select: { timezone: true } } } } },
  });
  if (!c?.startDate || !c.endDate || !['UPCOMING', 'ACTIVE'].includes(c.status)) return;
  const zones = c.participants.map((p) => zoneFor(c, p.user.timezone));
  if (zones.length === 0) return;

  const ends = zones.map((zone) => startOfDate(addDays(c.endDate!, 1), zone).getTime());
  const starts = zones.map((zone) => startOfDate(c.startDate!, zone).getTime());
  await prisma.competition.update({
    where: { id: c.id },
    data: {
      endTime: new Date(Math.max(...ends)),
      // A challenge already open keeps its start, so "start now" stays immediate.
      ...(c.status === 'UPCOMING' && c.startTime > now ? { startTime: new Date(Math.min(...starts)) } : {}),
    },
  });
}

type Db = Pick<Prisma.TransactionClient, 'competitionParticipant'>;

interface Seat {
  userId: string;
  closedThrough: string | null;
  skippedDates: string[];
  user: { timezone: string | null };
}

const isSeat = (p: object): p is Seat =>
  'skippedDates' in p && 'user' in p && typeof p.user === 'object' && p.user !== null && 'timezone' in p.user;

/** Each participant's calendar; empty for a challenge on a shared clock. */
export async function calendarsOf(
  db: Db,
  c: Dated & { id: string; participants?: ReadonlyArray<object> },
  now = new Date(),
): Promise<Map<string, Calendar>> {
  if (!isPersonal(c)) return new Map();
  // Use the participants already loaded when they carry what a calendar needs.
  const loaded = c.participants;
  const rows = loaded?.every(isSeat) ? loaded : await db.competitionParticipant.findMany({
    where: { competitionId: c.id },
    select: { userId: true, closedThrough: true, skippedDates: true, user: { select: { timezone: true } } },
  });
  return new Map(rows.map((p) => [p.userId, calendarFor(c, p, p.user.timezone, now)]));
}

/** A log dated on the last day can carry an instant a little past the end. */
export const logsUntil = (c: { startDate: string | null; endTime: Date }): Date =>
  isPersonal(c) ? new Date(c.endTime.getTime() + 26 * 3_600_000) : c.endTime;

/** A zone as others may see it: how far from UTC, without naming the place. */
function offsetOnly(zone: string, now = new Date()): string {
  const minutes = offsetMinutes(now, zone);
  if (minutes === 0) return 'UTC';
  const two = (n: number) => String(n).padStart(2, '0');
  const size = Math.abs(minutes);
  return `${minutes < 0 ? '-' : '+'}${two(Math.floor(size / 60))}:${two(size % 60)}`;
}

/** A challenge as one person sees it: their own window, and never another player's zone. */
export function viewedBy(c: Dated, userTimezone: string | null, participant: boolean, isCreator: boolean) {
  const rules = parseRulesConfig(c.rulesConfig);
  if (!c.startDate || !c.endDate) {
    const named = isCreator || !rules || rules.timezone === userTimezone;
    return {
      personalDays: false,
      startTime: c.startTime,
      endTime: c.endTime,
      rulesConfig: named ? rules : { ...rules, timezone: offsetOnly(rules.timezone || 'UTC') },
    };
  }
  const zone = zoneFor(c, userTimezone);
  const midnight = startOfDate(c.startDate, zone);
  return {
    personalDays: true,
    startTime: midnight > c.startTime ? midnight : c.startTime,
    endTime: startOfDate(addDays(c.endDate, 1), zone),
    rulesConfig: rules && { ...rules, timezone: (participant && userTimezone) || 'UTC' },
  };
}

/** One player's date, offset and time left, once their phone has said where it is. */
export function clockFor(
  c: Dated,
  p: { closedThrough: string | null; skippedDates: string[] },
  userTimezone: string | null,
  now = new Date(),
) {
  if (!userTimezone) return {};
  const { zone, today, endDate } = calendarFor(c, p, userTimezone, now);
  if (today > endDate) return {};
  return {
    localDate: today,
    utcOffsetMinutes: offsetMinutes(now, userTimezone),
    dayEndsAt: startOfDate(addDays(today, 1), zone).toISOString(),
  };
}
