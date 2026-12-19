import { describe, expect, it } from 'vitest';
import {
  DEFAULT_USER_PREFERENCES,
  mergeUserPreferences,
  normalizeUserPreferences,
  userPreferencesPatchSchema,
} from '../src/services/user-preferences.js';

describe('User Preferences Service', () => {
  it('returns defaults for null, undefined, or non-object values', () => {
    expect(normalizeUserPreferences(null)).toEqual(DEFAULT_USER_PREFERENCES);
    expect(normalizeUserPreferences(undefined)).toEqual(DEFAULT_USER_PREFERENCES);
    expect(normalizeUserPreferences('bad')).toEqual(DEFAULT_USER_PREFERENCES);
    expect(normalizeUserPreferences([1, 2, 3])).toEqual(DEFAULT_USER_PREFERENCES);
  });

  it('normalizes partial and malformed values safely', () => {
    expect(
      normalizeUserPreferences({
        weekStartsOn: 'SUNDAY',
        unitSystem: 'KELVIN',
        dailyStepsGoal: 12000,
        dailyActiveMinutesGoal: 2, // below minimum
        defaultLeaderboardScope: 'unknown',
      }),
    ).toEqual({
      weekStartsOn: 'SUNDAY',
      unitSystem: 'METRIC',
      dailyStepsGoal: 12000,
      dailyActiveMinutesGoal: 45,
      defaultLeaderboardScope: 'monthly',
      showGuildBoard: true,
      shareProgressPhotos: true,
    });
  });

  it('preserves untouched keys when merging a partial patch', () => {
    const existing = {
      weekStartsOn: 'MONDAY',
      unitSystem: 'IMPERIAL',
      dailyStepsGoal: 8500,
      dailyActiveMinutesGoal: 60,
      defaultLeaderboardScope: 'streaks',
      showGuildBoard: true,
      shareProgressPhotos: true,
    };

    expect(mergeUserPreferences(existing, { weekStartsOn: 'SUNDAY' })).toEqual({
      weekStartsOn: 'SUNDAY',
      unitSystem: 'IMPERIAL',
      dailyStepsGoal: 8500,
      dailyActiveMinutesGoal: 60,
      defaultLeaderboardScope: 'streaks',
      showGuildBoard: true,
      shareProgressPhotos: true,
    });
  });

  it('tolerates null optional fields in userPreferencesPatchSchema', () => {
    const parsed = userPreferencesPatchSchema.safeParse({
      weekStartsOn: 'SUNDAY',
      unitSystem: null,
      dailyStepsGoal: null,
      dailyActiveMinutesGoal: 30,
      defaultLeaderboardScope: null,
    });

    expect(parsed.success).toBe(true);
    if (parsed.success) {
      expect(parsed.data).toEqual({
        weekStartsOn: 'SUNDAY',
        unitSystem: undefined,
        dailyStepsGoal: undefined,
        dailyActiveMinutesGoal: 30,
        defaultLeaderboardScope: undefined,
      });
    }
  });

  it('rejects out-of-range goals and invalid enum values', () => {
    expect(userPreferencesPatchSchema.safeParse({ weekStartsOn: 'TUESDAY' }).success).toBe(false);
    expect(userPreferencesPatchSchema.safeParse({ unitSystem: 'NAUTICAL' }).success).toBe(false);
    expect(userPreferencesPatchSchema.safeParse({ dailyStepsGoal: 500 }).success).toBe(false);
    expect(userPreferencesPatchSchema.safeParse({ dailyStepsGoal: 200000 }).success).toBe(false);
    expect(userPreferencesPatchSchema.safeParse({ dailyActiveMinutesGoal: 4 }).success).toBe(false);
    expect(userPreferencesPatchSchema.safeParse({ dailyActiveMinutesGoal: 601 }).success).toBe(false);
    expect(
      userPreferencesPatchSchema.safeParse({ defaultLeaderboardScope: 'yearly' }).success,
    ).toBe(false);
  });
});
