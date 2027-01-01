import { describe, expect, it } from 'vitest';
import { liveStreak } from '../src/services/streak-service.js';

const now = new Date('2026-03-10T12:00:00.000Z');
const streak = (lastActivity: string | null) =>
  liveStreak({ currentStreak: 5, lastActivityDate: lastActivity ? new Date(lastActivity) : null, timezone: null }, now);

describe('liveStreak', () => {
  it('keeps the streak while today can still extend it', () => {
    expect(streak('2026-03-10T01:00:00.000Z')).toBe(5);
    expect(streak('2026-03-09T00:00:00.000Z')).toBe(5);
  });

  it("ends with the player's own day", () => {
    const yesterday = { currentStreak: 5, lastActivityDate: new Date('2026-03-08T00:00:00Z'), timezone: 'America/New_York' };
    // Still the 9th in New York.
    expect(liveStreak(yesterday, new Date('2026-03-10T03:00:00Z'))).toBe(5);
  });

  it('is zero once a whole day has been missed', () => {
    expect(streak('2026-03-08T23:59:59.000Z')).toBe(0);
    expect(streak(null)).toBe(0);
  });
});
