import { z } from 'zod';
import { nullToUndefined } from '../lib/zod-helpers.js';

export type WeekStartDay = 'MONDAY' | 'SUNDAY';
export type UnitSystem = 'METRIC' | 'IMPERIAL';
export type LeaderboardScopePref = 'monthly' | 'all_time' | 'streaks';

export interface UserPreferences {
  weekStartsOn: WeekStartDay;
  unitSystem: UnitSystem;
  dailyStepsGoal: number;
  dailyActiveMinutesGoal: number;
  defaultLeaderboardScope: LeaderboardScopePref;
  /** Viewer-side: show the guild activity board. */
  showGuildBoard: boolean;
  /** Author-side: new progress photos are shared to the guild board by default. */
  shareProgressPhotos: boolean;
}

export const DEFAULT_USER_PREFERENCES: UserPreferences = {
  weekStartsOn: 'MONDAY',
  unitSystem: 'METRIC',
  dailyStepsGoal: 10000,
  dailyActiveMinutesGoal: 45,
  defaultLeaderboardScope: 'monthly',
  showGuildBoard: true,
  shareProgressPhotos: true,
};

export const userPreferencesPatchSchema = z.object({
  weekStartsOn: nullToUndefined(z.enum(['MONDAY', 'SUNDAY']).optional()),
  unitSystem: nullToUndefined(z.enum(['METRIC', 'IMPERIAL']).optional()),
  dailyStepsGoal: nullToUndefined(z.coerce.number().int().min(1000).max(100000).optional()),
  dailyActiveMinutesGoal: nullToUndefined(z.coerce.number().int().min(5).max(600).optional()),
  defaultLeaderboardScope: nullToUndefined(z.enum(['monthly', 'all_time', 'streaks']).optional()),
  showGuildBoard: nullToUndefined(z.boolean().optional()),
  shareProgressPhotos: nullToUndefined(z.boolean().optional()),
});

export type UserPreferencesPatch = z.infer<typeof userPreferencesPatchSchema>;

function isPlainObject(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

/**
 * Safely normalizes arbitrary JSON from the database into a complete UserPreferences object,
 * falling back to DEFAULT_USER_PREFERENCES for missing or malformed fields.
 */
export function normalizeUserPreferences(raw: unknown): UserPreferences {
  if (!isPlainObject(raw)) {
    return { ...DEFAULT_USER_PREFERENCES };
  }

  const weekStartsOn: WeekStartDay =
    raw.weekStartsOn === 'MONDAY' || raw.weekStartsOn === 'SUNDAY'
      ? raw.weekStartsOn
      : DEFAULT_USER_PREFERENCES.weekStartsOn;

  const unitSystem: UnitSystem =
    raw.unitSystem === 'METRIC' || raw.unitSystem === 'IMPERIAL'
      ? raw.unitSystem
      : DEFAULT_USER_PREFERENCES.unitSystem;

  const rawSteps = Number(raw.dailyStepsGoal);
  const dailyStepsGoal =
    Number.isInteger(rawSteps) && rawSteps >= 1000 && rawSteps <= 100000
      ? rawSteps
      : DEFAULT_USER_PREFERENCES.dailyStepsGoal;

  const rawMinutes = Number(raw.dailyActiveMinutesGoal);
  const dailyActiveMinutesGoal =
    Number.isInteger(rawMinutes) && rawMinutes >= 5 && rawMinutes <= 600
      ? rawMinutes
      : DEFAULT_USER_PREFERENCES.dailyActiveMinutesGoal;

  const defaultLeaderboardScope: LeaderboardScopePref =
    raw.defaultLeaderboardScope === 'monthly' ||
    raw.defaultLeaderboardScope === 'all_time' ||
    raw.defaultLeaderboardScope === 'streaks'
      ? raw.defaultLeaderboardScope
      : DEFAULT_USER_PREFERENCES.defaultLeaderboardScope;

  return {
    weekStartsOn,
    unitSystem,
    dailyStepsGoal,
    dailyActiveMinutesGoal,
    defaultLeaderboardScope,
    showGuildBoard:
      typeof raw.showGuildBoard === 'boolean'
        ? raw.showGuildBoard
        : DEFAULT_USER_PREFERENCES.showGuildBoard,
    shareProgressPhotos:
      typeof raw.shareProgressPhotos === 'boolean'
        ? raw.shareProgressPhotos
        : DEFAULT_USER_PREFERENCES.shareProgressPhotos,
  };
}

export function mergeUserPreferences(
  existing: unknown,
  patch: Partial<UserPreferences>,
): UserPreferences {
  const base = normalizeUserPreferences(existing);
  return {
    weekStartsOn: patch.weekStartsOn ?? base.weekStartsOn,
    unitSystem: patch.unitSystem ?? base.unitSystem,
    dailyStepsGoal: patch.dailyStepsGoal ?? base.dailyStepsGoal,
    dailyActiveMinutesGoal: patch.dailyActiveMinutesGoal ?? base.dailyActiveMinutesGoal,
    defaultLeaderboardScope: patch.defaultLeaderboardScope ?? base.defaultLeaderboardScope,
    showGuildBoard: patch.showGuildBoard ?? base.showGuildBoard,
    shareProgressPhotos: patch.shareProgressPhotos ?? base.shareProgressPhotos,
  };
}
