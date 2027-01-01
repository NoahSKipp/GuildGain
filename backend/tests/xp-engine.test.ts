import { describe, expect, it } from 'vitest';
import {
  calculateStrengthVolumeKg,
  calculateXpPool,
  getLevelProgress,
  rankAndDistributeXp,
  xpRequiredForNextLevel,
} from '../src/services/xp-engine.js';

describe('XP Engine — Pool Calculation', () => {
  it('scales effort proportionally to difficulty and sport intensity', () => {
    const walk = calculateXpPool({
      sportCategory: 'WALKING',
      metricType: 'DISTANCE_KM',
      winCondition: 'FIRST_TO_GOAL',
      targetValue: 5,
      durationHours: 24,
      activeParticipants: 2,
    });
    const run = calculateXpPool({
      sportCategory: 'RUNNING',
      metricType: 'DISTANCE_KM',
      winCondition: 'FIRST_TO_GOAL',
      targetValue: 10,
      durationHours: 24,
      activeParticipants: 2,
    });

    expect(walk.poolXp).toBeGreaterThan(0);
    expect(run.effortScore).toBeGreaterThan(walk.effortScore);
    expect(run.poolXp).toBeGreaterThan(walk.poolXp);
  });

  it('scales logarithmically with duration so longer challenges pay more without exploding', () => {
    const oneDay = calculateXpPool({
      sportCategory: 'RUNNING',
      metricType: 'DISTANCE_KM',
      winCondition: 'MOST_IN_TIMEFRAME',
      targetValue: 20,
      durationHours: 24,
      activeParticipants: 4,
    });
    const sevenDays = calculateXpPool({
      sportCategory: 'RUNNING',
      metricType: 'DISTANCE_KM',
      winCondition: 'MOST_IN_TIMEFRAME',
      targetValue: 20,
      durationHours: 168,
      activeParticipants: 4,
    });
    const thirtyDays = calculateXpPool({
      sportCategory: 'RUNNING',
      metricType: 'DISTANCE_KM',
      winCondition: 'MOST_IN_TIMEFRAME',
      targetValue: 20,
      durationHours: 720,
      activeParticipants: 4,
    });

    expect(sevenDays.durationFactor).toBeGreaterThan(oneDay.durationFactor);
    expect(thirtyDays.durationFactor).toBeGreaterThan(sevenDays.durationFactor);
    // Logarithmic diminishing growth
    expect(thirtyDays.durationFactor - sevenDays.durationFactor).toBeLessThan(
      sevenDays.durationFactor - oneDay.durationFactor,
    );
  });

  it('caps participation multiplier at 2.5x', () => {
    const many = calculateXpPool({
      sportCategory: 'WALKING',
      metricType: 'STEPS',
      winCondition: 'FIRST_TO_GOAL',
      targetValue: 100_000,
      durationHours: 168,
      activeParticipants: 50,
    });
    expect(many.participationMultiplier).toBe(2.5);
  });

  it('enforces anti-farming guards (solo, < 1 hour, trivial target)', () => {
    const solo = calculateXpPool({
      sportCategory: 'RUNNING',
      metricType: 'DISTANCE_KM',
      winCondition: 'FIRST_TO_GOAL',
      targetValue: 10,
      durationHours: 24,
      activeParticipants: 1,
    });
    expect(solo.poolXp).toBe(0);
    expect(solo.ineligibleReason).toContain('2 active participants');

    const tooShort = calculateXpPool({
      sportCategory: 'RUNNING',
      metricType: 'DISTANCE_KM',
      winCondition: 'FIRST_TO_GOAL',
      targetValue: 10,
      durationHours: 0.5,
      activeParticipants: 3,
    });
    expect(tooShort.poolXp).toBe(0);
    expect(tooShort.ineligibleReason).toContain('Minimum competition duration');

    const trivial = calculateXpPool({
      sportCategory: 'WALKING',
      metricType: 'STEPS',
      winCondition: 'FIRST_TO_GOAL',
      targetValue: 200,
      durationHours: 48,
      activeParticipants: 4,
    });
    expect(trivial.poolXp).toBe(0);
    expect(trivial.ineligibleReason).toContain('minimum threshold');
  });
});

describe('XP Engine — Payout Distribution & Ties', () => {
  it('awards 100% winner-takes-all for 2–3 active participants', () => {
    const payouts = rankAndDistributeXp({
      poolXp: 400,
      winCondition: 'MOST_IN_TIMEFRAME',
      metricType: 'STEPS',
      participants: [
        { userId: 'u1', currentValue: 50_000 },
        { userId: 'u2', currentValue: 40_000 },
        { userId: 'u3', currentValue: 20_000 },
      ],
    });

    expect(payouts.map((p) => [p.userId, p.finalRank, p.xpAwarded])).toEqual([
      ['u1', 1, 400],
      ['u2', 2, 0],
      ['u3', 3, 0],
    ]);
  });

  it('splits 100% evenly on a 1st-place tie in 3-player competitions', () => {
    const payouts = rankAndDistributeXp({
      poolXp: 400,
      winCondition: 'MOST_IN_TIMEFRAME',
      metricType: 'DISTANCE_KM',
      participants: [
        { userId: 'u1', currentValue: 15 },
        { userId: 'u2', currentValue: 15 },
        { userId: 'u3', currentValue: 8 },
      ],
    });

    expect(payouts.map((p) => [p.userId, p.finalRank, p.xpAwarded])).toEqual([
      ['u1', 1, 200],
      ['u2', 1, 200],
      ['u3', 3, 0],
    ]);
  });

  it('awards 75% to 1st, 25% to 2nd, 0% to 3rd+ for 4+ active participants', () => {
    const payouts = rankAndDistributeXp({
      poolXp: 1000,
      winCondition: 'MOST_IN_TIMEFRAME',
      metricType: 'VOLUME_KG',
      participants: [
        { userId: 'u1', currentValue: 50_000 },
        { userId: 'u2', currentValue: 42_000 },
        { userId: 'u3', currentValue: 35_000 },
        { userId: 'u4', currentValue: 12_000 },
      ],
    });

    expect(payouts.map((p) => [p.userId, p.finalRank, p.xpAwarded])).toEqual([
      ['u1', 1, 750],
      ['u2', 2, 250],
      ['u3', 3, 0],
      ['u4', 4, 0],
    ]);
  });

  it('handles 1st-place tie in 4-player competition by combining 75% + 25% = 100%', () => {
    const payouts = rankAndDistributeXp({
      poolXp: 1000,
      winCondition: 'MOST_IN_TIMEFRAME',
      metricType: 'DISTANCE_KM',
      participants: [
        { userId: 'u1', currentValue: 30 },
        { userId: 'u2', currentValue: 30 },
        { userId: 'u3', currentValue: 20 },
        { userId: 'u4', currentValue: 10 },
      ],
    });

    expect(payouts.map((p) => [p.userId, p.finalRank, p.xpAwarded])).toEqual([
      ['u1', 1, 500],
      ['u2', 1, 500],
      ['u3', 3, 0],
      ['u4', 4, 0],
    ]);
  });

  it('handles 2nd-place tie in 4-player competition by splitting the 25% share', () => {
    const payouts = rankAndDistributeXp({
      poolXp: 1000,
      winCondition: 'MOST_IN_TIMEFRAME',
      metricType: 'STEPS',
      participants: [
        { userId: 'u1', currentValue: 90_000 },
        { userId: 'u2', currentValue: 70_000 },
        { userId: 'u3', currentValue: 70_000 },
        { userId: 'u4', currentValue: 40_000 },
      ],
    });

    expect(payouts.map((p) => [p.userId, p.finalRank, p.xpAwarded])).toEqual([
      ['u1', 1, 750],
      ['u2', 2, 125],
      ['u3', 2, 125],
      ['u4', 4, 0],
    ]);
  });

  it('ranks FIRST_TO_GOAL by earliest goalCompletedAt timestamp', () => {
    const t1 = new Date('2026-12-01T10:00:00Z');
    const t2 = new Date('2026-12-01T12:00:00Z');

    const payouts = rankAndDistributeXp({
      poolXp: 500,
      winCondition: 'FIRST_TO_GOAL',
      targetValue: 10,
      metricType: 'DISTANCE_KM',
      participants: [
        { userId: 'u1', currentValue: 12, goalCompletedAt: t2 },
        { userId: 'u2', currentValue: 10, goalCompletedAt: t1 },
        { userId: 'u3', currentValue: 7, goalCompletedAt: null },
      ],
    });

    expect(payouts[0]?.userId).toBe('u2');
    expect(payouts[0]?.xpAwarded).toBe(500);
    expect(payouts[1]?.userId).toBe('u1');
    expect(payouts[1]?.xpAwarded).toBe(0);
  });

  it('drops inactive participants below minimum threshold from active payout count', () => {
    // 4 joined, only 3 actually logged >= 1,000 steps => winner-takes-all!
    const payouts = rankAndDistributeXp({
      poolXp: 600,
      winCondition: 'MOST_IN_TIMEFRAME',
      metricType: 'STEPS',
      participants: [
        { userId: 'u1', currentValue: 10_000 },
        { userId: 'u2', currentValue: 8_000 },
        { userId: 'u3', currentValue: 5_000 },
        { userId: 'u4', currentValue: 200 },
      ],
    });

    expect(payouts.find((p) => p.userId === 'u1')?.xpAwarded).toBe(600);
    expect(payouts.find((p) => p.userId === 'u2')?.xpAwarded).toBe(0);
    expect(payouts.find((p) => p.userId === 'u4')?.isActive).toBe(false);
  });

  it('ranks disqualified highest scorer last with 0 XP in MOST_IN_TIMEFRAME', () => {
    const payouts = rankAndDistributeXp({
      poolXp: 600,
      winCondition: 'MOST_IN_TIMEFRAME',
      metricType: 'STEPS',
      participants: [
        { userId: 'u-dq', currentValue: 25_000, isEliminated: true },
        { userId: 'u1', currentValue: 18_000, isEliminated: false },
        { userId: 'u2', currentValue: 12_000, isEliminated: false },
      ],
    });

    expect(payouts.map((p) => [p.userId, p.finalRank, p.xpAwarded])).toEqual([
      ['u1', 1, 600],
      ['u2', 2, 0],
      ['u-dq', 3, 0],
    ]);
  });

  it('awards 100% to sole survivor in 4-player competition and 0 XP if everyone is disqualified', () => {
    const soleSurvivor = rankAndDistributeXp({
      poolXp: 1000,
      winCondition: 'MOST_IN_TIMEFRAME',
      metricType: 'DISTANCE_KM',
      participants: [
        { userId: 'u1', currentValue: 12, isEliminated: false },
        { userId: 'u2', currentValue: 20, isEliminated: true },
        { userId: 'u3', currentValue: 15, isEliminated: true },
        { userId: 'u4', currentValue: 10, isEliminated: true },
      ],
    });

    expect(soleSurvivor.find((p) => p.userId === 'u1')).toMatchObject({
      finalRank: 1,
      xpAwarded: 1000,
    });
    expect(soleSurvivor.filter((p) => p.userId !== 'u1').every((p) => p.xpAwarded === 0)).toBe(true);

    const allDq = rankAndDistributeXp({
      poolXp: 1000,
      winCondition: 'MOST_IN_TIMEFRAME',
      metricType: 'DISTANCE_KM',
      participants: [
        { userId: 'u1', currentValue: 12, isEliminated: true },
        { userId: 'u2', currentValue: 20, isEliminated: true },
      ],
    });
    expect(allDq.every((p) => p.xpAwarded === 0)).toBe(true);
  });
});

describe('XP Engine — Level Curve & Strength Volume', () => {
  it('computes smooth RPG level curve using 100 * level^1.5', () => {
    expect(xpRequiredForNextLevel(1)).toBe(100);
    expect(xpRequiredForNextLevel(2)).toBe(283);
    expect(xpRequiredForNextLevel(3)).toBe(520);

    expect(getLevelProgress(0)).toMatchObject({ level: 1, xpIntoCurrentLevel: 0, xpForNextLevel: 100 });
    expect(getLevelProgress(150)).toMatchObject({ level: 2, xpIntoCurrentLevel: 50, xpForNextLevel: 283 });
    expect(getLevelProgress(383)).toMatchObject({ level: 3, xpIntoCurrentLevel: 0, xpForNextLevel: 520 });
  });

  it('calculates strength volume accurately', () => {
    expect(calculateStrengthVolumeKg(4, 10, 80)).toBe(3200);
    expect(calculateStrengthVolumeKg(5, 5, 102.5)).toBe(2562.5);
  });
});

describe('XP Engine — daily quota ties', () => {
  const payout = (players: Array<[string, number, number]>) =>
    Object.fromEntries(
      rankAndDistributeXp({
        poolXp: 4444,
        winCondition: 'DAILY_QUOTA_STREAK',
        metricType: 'REPS',
        participants: players.map(([userId, currentValue, completedPeriods]) => ({ userId, currentValue, completedPeriods })),
      } as Parameters<typeof rankAndDistributeXp>[0]).map((p) => [p.userId, [p.finalRank, p.xpAwarded]]),
    );

  it('ignores extra reps between players who cleared the same days', () => {
    expect(payout([['a', 66_795, 365], ['b', 99_999, 365], ['c', 66_796, 365], ['d', 66_795, 365]])).toEqual({
      a: [1, 1111], b: [1, 1111], c: [1, 1111], d: [1, 1111],
    });
  });

  it('puts one more cleared day above any number of extra reps', () => {
    expect(payout([['a', 66_795, 365], ['b', 500_000, 364], ['c', 66_000, 364], ['d', 60_000, 300]])).toEqual({
      a: [1, 3333], b: [2, 555], c: [2, 555], d: [4, 0],
    });
  });

  it('does not tie someone who logged with someone who never did', () => {
    const result = payout([['a', 40, 0], ['b', 30, 0], ['c', 0, 0], ['d', 0, 0]]);
    expect(result.a![0]).toBe(1);
    expect(result.b![0]).toBe(2);
  });
});
