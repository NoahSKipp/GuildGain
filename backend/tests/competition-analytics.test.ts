import { CompetitionStatus, MetricType, WinCondition } from '@prisma/client';
import { describe, expect, it } from 'vitest';
import { computeCompetitionAnalytics } from '../src/services/competition-analytics.js';

describe('Competition Visual Analytics Engine', () => {
  it('computes 2-player HEAD_TO_HEAD telemetry with viewer on left, series record, win outlook, and 4 mirrored breakdown rows', () => {
    const start = new Date('2027-01-01T00:00:00Z');
    const end = new Date('2027-01-07T23:59:59Z');
    const now = new Date('2027-01-04T12:00:00Z');

    const analytics = computeCompetitionAnalytics({
      competition: {
        id: 'c-h2h',
        metricType: MetricType.DISTANCE_KM,
        winCondition: WinCondition.FIRST_TO_GOAL,
        targetValue: 30,
        unitLabel: null,
        startTime: start,
        endTime: end,
        status: CompetitionStatus.ACTIVE,
        rulesConfig: { version: 1, timezone: 'UTC', cadence: 'NONE' },
      },
      participants: [
        {
          userId: 'jordan',
          username: 'jordan',
          displayName: 'Jordan',
          avatarUrl: null,
          level: 3,
          currentValue: 18,
          completedPeriods: 0,
          missedPeriods: 0,
          isEliminated: false,
          rank: 1,
          xpAwarded: 0,
        },
        {
          userId: 'viewer',
          username: 'noah',
          displayName: 'Noah',
          avatarUrl: null,
          level: 4,
          currentValue: 15,
          completedPeriods: 0,
          missedPeriods: 0,
          isEliminated: false,
          rank: 2,
          xpAwarded: 0,
        },
      ],
      logs: [
        // Day 1: viewer wins (5 vs 4)
        { id: 'l1', userId: 'viewer', metricType: MetricType.DISTANCE_KM, value: 5, source: 'HEALTH_CONNECT', recordedAt: new Date('2027-01-01T08:00:00Z') },
        { id: 'l2', userId: 'jordan', metricType: MetricType.DISTANCE_KM, value: 4, source: 'HEALTH_CONNECT', recordedAt: new Date('2027-01-01T09:00:00Z') },
        // Day 2: tie (5 vs 5)
        { id: 'l3', userId: 'viewer', metricType: MetricType.DISTANCE_KM, value: 5, source: 'HEALTH_CONNECT', recordedAt: new Date('2027-01-02T08:00:00Z') },
        { id: 'l4', userId: 'jordan', metricType: MetricType.DISTANCE_KM, value: 5, source: 'HEALTH_CONNECT', recordedAt: new Date('2027-01-02T09:00:00Z') },
        // Day 3: jordan wins (9 vs 0)
        { id: 'l5', userId: 'jordan', metricType: MetricType.DISTANCE_KM, value: 9, source: 'MANUAL', recordedAt: new Date('2027-01-03T18:00:00Z') },
        // Day 4 (today): viewer wins (5 vs 0)
        { id: 'l6', userId: 'viewer', metricType: MetricType.DISTANCE_KM, value: 5, source: 'HEALTH_CONNECT', recordedAt: new Date('2027-01-04T07:30:00Z') },
      ],
      viewerUserId: 'viewer',
      now,
    });

    expect(analytics.mode).toBe('HEAD_TO_HEAD');
    expect(analytics.timeProgress.dayLabel).toBe('DAY 4 OF 7');
    expect(analytics.headToHead).not.toBeNull();
    const h2h = analytics.headToHead!;
    expect(h2h.leftUserId).toBe('viewer');
    expect(h2h.rightUserId).toBe('jordan');
    expect(h2h.seriesRecord).toEqual({ leftWins: 2, rightWins: 1, ties: 1 });
    expect(h2h.winOutlook.leftPct + h2h.winOutlook.rightPct).toBe(100);
    // Jordan has 18 vs Noah 15 so rightPct > leftPct
    expect(h2h.winOutlook.rightPct).toBeGreaterThan(h2h.winOutlook.leftPct);
    expect(h2h.leadSummary).toBe('Jordan leads by 3.0 km');
    expect(h2h.breakdownRows).toHaveLength(4);
    expect(h2h.breakdownRows[0]!.label).toBe('Today');
    expect(h2h.breakdownRows[0]!.leftValue).toBe(5);
    expect(h2h.breakdownRows[0]!.rightValue).toBe(0);
    expect(h2h.breakdownRows[3]!.label).toBe('Best day');
    expect(h2h.breakdownRows[3]!.rightValue).toBe(9);
    expect(analytics.dailySeries).toHaveLength(4);
    expect(analytics.recentFeed[0]!.id).toBe('l6');
  });

  it('handles zero-log ties gracefully with no NaN values', () => {
    const analytics = computeCompetitionAnalytics({
      competition: {
        id: 'c-zero',
        metricType: MetricType.STEPS,
        winCondition: WinCondition.MOST_IN_TIMEFRAME,
        targetValue: null,
        unitLabel: null,
        startTime: new Date('2027-01-01T00:00:00Z'),
        endTime: new Date('2027-01-01T00:00:00Z'),
        status: CompetitionStatus.ACTIVE,
        rulesConfig: null,
      },
      participants: [
        { userId: 'u1', username: 'u1', displayName: 'A', avatarUrl: null, level: 1, currentValue: 0, completedPeriods: 0, missedPeriods: 0, isEliminated: false, rank: 1, xpAwarded: 0 },
        { userId: 'u2', username: 'u2', displayName: 'B', avatarUrl: null, level: 1, currentValue: 0, completedPeriods: 0, missedPeriods: 0, isEliminated: false, rank: 1, xpAwarded: 0 },
      ],
      logs: [],
      viewerUserId: 'u1',
      now: new Date('2027-01-01T00:00:00Z'),
    });

    expect(analytics.headToHead?.winOutlook.leftPct).toBe(50);
    expect(analytics.headToHead?.winOutlook.rightPct).toBe(50);
    expect(analytics.headToHead?.leadSummary).toContain('Tied');
    expect(Number.isNaN(analytics.timeProgress.elapsedPct)).toBe(false);
    expect(analytics.headToHead?.breakdownRows.every((r) => !Number.isNaN(r.maxValue))).toBe(true);
  });

  it('computes multi-metric breakdown rows for MULTI_METRIC_POINTS 1v1 competitions', () => {
    const analytics = computeCompetitionAnalytics({
      competition: {
        id: 'c-multi',
        metricType: MetricType.CUSTOM_POINTS,
        winCondition: WinCondition.MULTI_METRIC_POINTS,
        targetValue: 100,
        unitLabel: 'pts',
        startTime: new Date('2027-01-01T00:00:00Z'),
        endTime: new Date('2027-01-07T23:59:59Z'),
        status: CompetitionStatus.ACTIVE,
        rulesConfig: {
          version: 1,
          timezone: 'UTC',
          cadence: 'NONE',
          metricWeights: [
            { metricType: MetricType.DISTANCE_KM, pointsPerUnit: 10, label: 'Run' },
            { metricType: MetricType.REPS, exerciseFilter: 'Pushups', pointsPerUnit: 0.5, label: 'Pushups' },
          ],
        },
      },
      participants: [
        { userId: 'u1', username: 'u1', displayName: 'Alice', avatarUrl: null, level: 2, currentValue: 70, completedPeriods: 0, missedPeriods: 0, isEliminated: false, rank: 1, xpAwarded: 0 },
        { userId: 'u2', username: 'u2', displayName: 'Bob', avatarUrl: null, level: 2, currentValue: 30, completedPeriods: 0, missedPeriods: 0, isEliminated: false, rank: 2, xpAwarded: 0 },
      ],
      logs: [
        { id: 'm1', userId: 'u1', metricType: MetricType.DISTANCE_KM, value: 5, source: 'HEALTH_CONNECT', recordedAt: new Date('2027-01-02T09:00:00Z') },
        { id: 'm2', userId: 'u1', metricType: MetricType.REPS, value: 40, metadata: { exerciseName: 'Pushups' }, source: 'MANUAL', recordedAt: new Date('2027-01-02T10:00:00Z') },
        { id: 'm3', userId: 'u2', metricType: MetricType.DISTANCE_KM, value: 3, source: 'HEALTH_CONNECT', recordedAt: new Date('2027-01-02T11:00:00Z') },
      ],
      viewerUserId: 'u1',
      now: new Date('2027-01-02T12:00:00Z'),
    });

    expect(analytics.headToHead?.breakdownRows).toHaveLength(2);
    expect(analytics.headToHead?.breakdownRows[0]).toMatchObject({ label: 'Run', leftValue: 50, rightValue: 30 });
    expect(analytics.headToHead?.breakdownRows[1]).toMatchObject({ label: 'Pushups', leftValue: 20, rightValue: 0 });
  });

  it('returns GROUP mode with null headToHead for 3+ players and populates per-participant gaps and dailySeries', () => {
    const start = new Date('2027-01-01T00:00:00Z');
    const end = new Date('2027-01-05T23:59:59Z');
    const analytics = computeCompetitionAnalytics({
      competition: {
        id: 'c-grp',
        metricType: MetricType.STEPS,
        winCondition: WinCondition.MOST_IN_TIMEFRAME,
        targetValue: null,
        unitLabel: null,
        startTime: start,
        endTime: end,
        status: CompetitionStatus.ACTIVE,
        rulesConfig: null,
      },
      participants: [
        { userId: 'p1', username: 'p1', displayName: 'One', avatarUrl: null, level: 2, currentValue: 20000, completedPeriods: 0, missedPeriods: 0, isEliminated: false, rank: 1, xpAwarded: 0 },
        { userId: 'p2', username: 'p2', displayName: 'Two', avatarUrl: null, level: 2, currentValue: 15000, completedPeriods: 0, missedPeriods: 0, isEliminated: false, rank: 2, xpAwarded: 0 },
        { userId: 'p3', username: 'p3', displayName: 'Three', avatarUrl: null, level: 1, currentValue: 10000, completedPeriods: 0, missedPeriods: 0, isEliminated: false, rank: 3, xpAwarded: 0 },
        { userId: 'p4', username: 'p4', displayName: 'Four', avatarUrl: null, level: 1, currentValue: 5000, completedPeriods: 0, missedPeriods: 0, isEliminated: false, rank: 4, xpAwarded: 0 },
      ],
      logs: [
        { id: 'g1', userId: 'p1', metricType: MetricType.STEPS, value: 12000, source: 'HEALTH_CONNECT', recordedAt: new Date('2027-01-01T10:00:00Z') },
        { id: 'g2', userId: 'p1', metricType: MetricType.STEPS, value: 8000, source: 'HEALTH_CONNECT', recordedAt: new Date('2027-01-02T10:00:00Z') },
        { id: 'g3', userId: 'p2', metricType: MetricType.STEPS, value: 15000, source: 'HEALTH_CONNECT', recordedAt: new Date('2027-01-02T11:00:00Z') },
      ],
      viewerUserId: 'p4',
      now: new Date('2027-01-02T12:00:00Z'),
    });

    expect(analytics.mode).toBe('GROUP');
    expect(analytics.headToHead).toBeNull();
    expect(analytics.participants.find((p) => p.userId === 'p1')?.gapToLeader).toBe(0);
    expect(analytics.participants.find((p) => p.userId === 'p2')?.todayValue).toBe(15000);
    expect(analytics.participants.find((p) => p.userId === 'p4')?.gapToLeader).toBe(15000);
    expect(analytics.dailySeries).toHaveLength(2);
    expect(analytics.recentFeed).toHaveLength(3);
  });
});
