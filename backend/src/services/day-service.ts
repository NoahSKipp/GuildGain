import { getLocalDateKey, keepWallClock } from './rules-engine.js';

const DAY = 86_400_000;

/** An IANA zone name the server can count days in. Bare offsets such as +05:30 are refused. */
export function isZone(id: unknown): id is string {
  if (typeof id !== 'string' || id.length > 64 || !/^[A-Za-z]/.test(id)) return false;
  try {
    new Intl.DateTimeFormat('en-US', { timeZone: id });
    return true;
  } catch {
    return false;
  }
}

export const addDays = (date: string, n: number): string =>
  new Date(Date.parse(date) + n * DAY).toISOString().slice(0, 10);

/** Midnight at the start of [date] in [zone]. */
export const startOfDate = (date: string, zone: string): Date =>
  keepWallClock(new Date(Date.parse(date)), 'UTC', zone);

export const dateIn = (at: Date, zone: string): string => getLocalDateKey(at, zone);

/** How far [zone] is ahead of UTC at [at]. */
export function offsetMinutes(at: Date, zone: string): number {
  return Math.round((at.getTime() - keepWallClock(at, 'UTC', zone).getTime()) / 60_000);
}

/** The date a log counts for: the one it was made on, else its date in [fallbackZone]. */
export const logDate = (log: { localDate?: string | null; recordedAt: Date }, fallbackZone: string): string =>
  log.localDate ?? dateIn(log.recordedAt, fallbackZone);
