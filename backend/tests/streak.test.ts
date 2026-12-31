import { describe, expect, it } from 'vitest';
import { liveStreak } from '../src/services/streak-service.js';

const now = new Date('2026-03-10T12:00:00.000Z');
const streak = (lastActivity: string | null) =>
  liveStreak({ currentStreak: 5, lastActivityDate: lastActivity ? new Date(lastActivity) : null }, now);

describe('liveStreak', () => {
  it('keeps the streak while today can still extend it', () => {
    expect(streak('2026-03-10T01:00:00.000Z')).toBe(5);
    expect(streak('2026-03-09T00:00:00.000Z')).toBe(5);
  });

  it('is zero once a whole day has been missed', () => {
    expect(streak('2026-03-08T23:59:59.000Z')).toBe(0);
    expect(streak(null)).toBe(0);
  });
});
