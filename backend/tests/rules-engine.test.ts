import { MetricType, WinCondition } from '@prisma/client';
import { describe, expect, it } from 'vitest';
import {
  competitionRulesConfigSchema,
  evaluateParticipantLogs,
  generatePeriodSchedule,
  previewCompetitionSchedule,
} from '../src/services/rules-engine.js';
import {
  hashPassword,
  signLocalAccessToken,
  signLocalRefreshToken,
  verifyLocalToken,
  verifyPassword,
} from '../src/services/server-settings-service.js';
import { calculateXpPool, rankAndDistributeXp } from '../src/services/xp-engine.js';

describe('Complex Competition Rules Engine', () => {
  it('generates exact 365-day linear pushup progression (1..365 => 66,795 total)', () => {
    const start = new Date('2027-01-01T00:00:00Z');
    const end = new Date('2027-12-31T23:59:59Z');
    const rules = competitionRulesConfigSchema.parse({
      version: 1,
      unitLabel: 'pushups',
      exerciseFilter: 'Pushups',
      timezone: 'UTC',
      cadence: 'DAILY',
      progression: {
        type: 'LINEAR',
        baseTarget: 1,
        increment: 1,
      },
      gracePeriods: 3,
    });

    const schedule = generatePeriodSchedule(start, end, rules);
    expect(schedule).toHaveLength(365);
    expect(schedule[0]!.target).toBe(1);
    expect(schedule[99]!.target).toBe(100);
    expect(schedule[364]!.target).toBe(365);

    const preview = previewCompetitionSchedule({
      startTime: start,
      endTime: end,
      metricType: MetricType.REPS,
      winCondition: WinCondition.DAILY_QUOTA_STREAK,
      unitLabel: 'pushups',
      rulesConfig: rules,
    });
    expect(preview.totalPeriods).toBe(365);
    expect(preview.cumulativeTarget).toBe(66795);
    expect(preview.checkpoints.length).toBeGreaterThanOrEqual(4);
    expect(preview.checkpoints[0]!.target).toBe(1);
    expect(preview.checkpoints[preview.checkpoints.length - 1]!.target).toBe(365);
  });

  it('supports STEP_UP, MULTIPLICATIVE, EXPLICIT_SCHEDULE, and maxTarget caps', () => {
    const start = new Date('2027-01-01T00:00:00Z');
    const end = new Date('2027-01-10T23:59:59Z');

    const stepUp = generatePeriodSchedule(
      start,
      end,
      competitionRulesConfigSchema.parse({
        cadence: 'DAILY',
        progression: { type: 'STEP_UP', baseTarget: 10, increment: 5, everyNPeriods: 3, maxTarget: 20 },
      }),
    );
    expect(stepUp.map((p) => p.target)).toEqual([10, 10, 10, 15, 15, 15, 20, 20, 20, 20]);

    const mult = generatePeriodSchedule(
      new Date('2027-01-01T00:00:00Z'),
      new Date('2027-01-03T23:59:59Z'),
      competitionRulesConfigSchema.parse({
        cadence: 'DAILY',
        progression: { type: 'MULTIPLICATIVE', baseTarget: 10, multiplier: 1.5 },
      }),
    );
    expect(mult.map((p) => p.target)).toEqual([10, 15, 22.5]);

    const explicit = generatePeriodSchedule(
      new Date('2027-01-01T00:00:00Z'),
      new Date('2027-01-04T23:59:59Z'),
      competitionRulesConfigSchema.parse({
        cadence: 'DAILY',
        progression: { type: 'EXPLICIT_SCHEDULE', baseTarget: 1, schedule: [5, 10, 25] },
      }),
    );
    expect(explicit.map((p) => p.target)).toEqual([5, 10, 25, 25]);
  });

  it('handles BANK_SURPLUS and ROLLOVER_DEFICIT carryover modes accurately', () => {
    const start = new Date('2027-01-01T00:00:00Z');
    const end = new Date('2027-01-03T23:59:59Z');

    const bankRules = competitionRulesConfigSchema.parse({
      cadence: 'DAILY',
      progression: { type: 'FIXED', baseTarget: 10 },
      carryOverMode: 'BANK_SURPLUS',
    });
    const bankEval = evaluateParticipantLogs({
      logs: [
        { metricType: MetricType.REPS, value: 25, recordedAt: new Date('2027-01-01T12:00:00Z') },
        // Day 2: 0 logged, 15 banked covers 10 -> 5 banked left
        // Day 3: 5 logged + 5 banked = 10 -> clears all 3!
        { metricType: MetricType.REPS, value: 5, recordedAt: new Date('2027-01-03T12:00:00Z') },
      ],
      competitionId: 'c1',
      metricType: MetricType.REPS,
      winCondition: WinCondition.DAILY_QUOTA_STREAK,
      targetValue: 30,
      startTime: start,
      endTime: end,
      rules: bankRules,
      now: new Date('2027-01-04T12:00:00Z'),
      finalizeAllPeriods: true,
    });
    expect(bankEval.completedPeriods).toBe(3);
    expect(bankEval.missedPeriods).toBe(0);

    const deficitRules = competitionRulesConfigSchema.parse({
      cadence: 'DAILY',
      progression: { type: 'FIXED', baseTarget: 10 },
      carryOverMode: 'ROLLOVER_DEFICIT',
    });
    const deficitEval = evaluateParticipantLogs({
      logs: [
        { metricType: MetricType.REPS, value: 6, recordedAt: new Date('2027-01-01T12:00:00Z') }, // -4 deficit
        { metricType: MetricType.REPS, value: 14, recordedAt: new Date('2027-01-02T12:00:00Z') }, // meets 14!
        { metricType: MetricType.REPS, value: 10, recordedAt: new Date('2027-01-03T12:00:00Z') }, // meets 10!
      ],
      competitionId: 'c2',
      metricType: MetricType.REPS,
      winCondition: WinCondition.DAILY_QUOTA_STREAK,
      targetValue: 30,
      startTime: start,
      endTime: end,
      rules: deficitRules,
      now: new Date('2027-01-04T12:00:00Z'),
      finalizeAllPeriods: true,
    });
    expect(deficitEval.completedPeriods).toBe(2);
    expect(deficitEval.missedPeriods).toBe(1);
  });

  it('evaluates LAST_STANDING grace days and ranks survivors ahead of eliminated players', () => {
    const start = new Date('2027-01-01T00:00:00Z');
    const end = new Date('2027-01-04T23:59:59Z');
    const rules = competitionRulesConfigSchema.parse({
      cadence: 'DAILY',
      progression: { type: 'FIXED', baseTarget: 10 },
      gracePeriods: 1,
      eliminateOnMiss: true,
    });

    const survivor = evaluateParticipantLogs({
      logs: [
        { metricType: MetricType.REPS, value: 10, recordedAt: new Date('2027-01-01T10:00:00Z') },
        // misses Day 2 (grace period used)
        { metricType: MetricType.REPS, value: 10, recordedAt: new Date('2027-01-03T10:00:00Z') },
        { metricType: MetricType.REPS, value: 10, recordedAt: new Date('2027-01-04T10:00:00Z') },
      ],
      competitionId: 'c3',
      metricType: MetricType.REPS,
      winCondition: WinCondition.LAST_STANDING,
      targetValue: 40,
      startTime: start,
      endTime: end,
      rules,
      finalizeAllPeriods: true,
    });
    expect(survivor.isEliminated).toBe(false);
    expect(survivor.missedPeriods).toBe(1);

    const elim = evaluateParticipantLogs({
      logs: [
        { metricType: MetricType.REPS, value: 50, recordedAt: new Date('2027-01-01T10:00:00Z') },
        { metricType: MetricType.REPS, value: 50, recordedAt: new Date('2027-01-02T10:00:00Z') },
        // misses Day 3 and Day 4 (2 misses > 1 grace)
      ],
      competitionId: 'c3',
      metricType: MetricType.REPS,
      winCondition: WinCondition.LAST_STANDING,
      targetValue: 40,
      startTime: start,
      endTime: end,
      rules,
      finalizeAllPeriods: true,
    });
    expect(elim.isEliminated).toBe(true);
    expect(elim.missedPeriods).toBe(2);

    // Survivor (30 reps) must rank #1 over eliminated player (100 reps)
    const pool = calculateXpPool({
      sportCategory: 'GENERAL_FITNESS',
      metricType: MetricType.REPS,
      winCondition: WinCondition.LAST_STANDING,
      targetValue: 40,
      durationHours: 96,
      activeParticipants: 2,
    });
    const ranked = rankAndDistributeXp({
      poolXp: pool.poolXp,
      winCondition: WinCondition.LAST_STANDING,
      metricType: MetricType.REPS,
      participants: [
        { userId: 'elim', currentValue: elim.totalScore, completedPeriods: elim.completedPeriods, isEliminated: true },
        { userId: 'surv', currentValue: survivor.totalScore, completedPeriods: survivor.completedPeriods, isEliminated: false },
      ],
    });
    expect(ranked[0]!.userId).toBe('surv');
    expect(ranked[0]!.finalRank).toBe(1);
    expect(ranked[0]!.xpAwarded).toBe(pool.poolXp);
    expect(ranked[1]!.xpAwarded).toBe(0);
  });

  it('filters activeDaysOfWeek (Mon-Fri), exerciseFilter, weekendMultiplier, dailyCap, and multi-metric weights', () => {
    // 2027-01-01 is Friday, 2027-01-02 Sat, 2027-01-03 Sun, 2027-01-04 Mon
    const weekdays = generatePeriodSchedule(
      new Date('2027-01-01T00:00:00Z'),
      new Date('2027-01-04T23:59:59Z'),
      competitionRulesConfigSchema.parse({
        cadence: 'DAILY',
        activeDaysOfWeek: [1, 2, 3, 4, 5],
        progression: { type: 'FIXED', baseTarget: 10000 },
      }),
    );
    expect(weekdays.map((p) => p.startDateKey)).toEqual(['2027-01-01', '2027-01-04']);

    const decathlonRules = competitionRulesConfigSchema.parse({
      cadence: 'NONE',
      dailyCap: 100,
      weekendMultiplier: 1.5,
      metricWeights: [
        { metricType: 'DISTANCE_KM', pointsPerUnit: 10 },
        { metricType: 'REPS', exerciseFilter: 'Pushups', pointsPerUnit: 0.5 },
      ],
    });

    const evalDecathlon = evaluateParticipantLogs({
      logs: [
        // Friday (1x): 5km (50) + 40 Pushups (20) + 100 Squats (ignored) = 70
        {
          metricType: MetricType.DISTANCE_KM,
          value: 5,
          recordedAt: new Date('2027-01-01T08:00:00Z'),
        },
        {
          metricType: MetricType.REPS,
          value: 40,
          metadata: { exerciseName: 'Pushups' },
          recordedAt: new Date('2027-01-01T09:00:00Z'),
        },
        {
          metricType: MetricType.REPS,
          value: 100,
          metadata: { exerciseName: 'Air Squats' },
          recordedAt: new Date('2027-01-01T10:00:00Z'),
        },
        // Saturday (1.5x): 10km * 10 * 1.5 = 150 -> capped at dailyCap 100
        {
          metricType: MetricType.DISTANCE_KM,
          value: 10,
          recordedAt: new Date('2027-01-02T08:00:00Z'),
        },
      ],
      competitionId: 'dec1',
      metricType: MetricType.CUSTOM_POINTS,
      winCondition: WinCondition.MULTI_METRIC_POINTS,
      targetValue: 500,
      startTime: new Date('2027-01-01T00:00:00Z'),
      endTime: new Date('2027-01-07T23:59:59Z'),
      rules: decathlonRules,
    });
    expect(evalDecathlon.totalScore).toBe(170);
  });

  it('never marks the current open day as missed before day end', () => {
    const start = new Date('2027-01-01T00:00:00Z');
    const end = new Date('2027-01-03T23:59:59Z');
    const rules = competitionRulesConfigSchema.parse({
      cadence: 'DAILY',
      progression: { type: 'LINEAR', baseTarget: 1, increment: 1 },
      gracePeriods: 0,
      eliminateOnMiss: true,
    });

    const midDayEval = evaluateParticipantLogs({
      logs: [{ metricType: MetricType.REPS, value: 1, recordedAt: new Date('2027-01-01T07:00:00Z') }],
      competitionId: 'c4',
      metricType: MetricType.REPS,
      winCondition: WinCondition.LAST_STANDING,
      targetValue: 6,
      startTime: start,
      endTime: end,
      rules,
      now: new Date('2027-01-02T09:00:00Z'),
      finalizeAllPeriods: false,
    });
    expect(midDayEval.completedPeriods).toBe(1);
    expect(midDayEval.missedPeriods).toBe(0);
    expect(midDayEval.isEliminated).toBe(false);
    expect(midDayEval.currentPeriodNumber).toBe(2);
    expect(midDayEval.currentPeriodTarget).toBe(2);
  });

  it('accepts explicit null values for optional and defaulted rulesConfig fields', () => {
    const parsed = competitionRulesConfigSchema.safeParse({
      version: null,
      unitLabel: null,
      exerciseFilter: null,
      timezone: null,
      cadence: 'DAILY',
      customPeriodDays: null,
      activeDaysOfWeek: null,
      progression: {
        type: 'LINEAR',
        baseTarget: 5,
        increment: 2,
        everyNPeriods: null,
        multiplier: null,
        maxTarget: null,
        schedule: null,
      },
      carryOverMode: null,
      dailyCap: null,
      gracePeriods: null,
      eliminateOnMiss: null,
      maxMissedDays: null,
      missCountMode: null,
      weekendMultiplier: null,
      metricWeights: null,
    });

    expect(parsed.success).toBe(true);
    if (parsed.success) {
      expect(parsed.data.version).toBe(1);
      expect(parsed.data.timezone).toBe('UTC');
      expect(parsed.data.carryOverMode).toBe('NONE');
      expect(parsed.data.gracePeriods).toBe(0);
      expect(parsed.data.eliminateOnMiss).toBe(false);
      expect(parsed.data.maxMissedDays).toBeUndefined();
      expect(parsed.data.missCountMode).toBe('TOTAL');
      expect(parsed.data.progression?.increment).toBe(2);
      expect(parsed.data.progression?.everyNPeriods).toBeUndefined();
    }
  });

  it('disqualifies non-cadence MOST_IN_TIMEFRAME on CONSECUTIVE vs TOTAL missed days', () => {
    const start = new Date('2027-01-01T00:00:00Z');
    const end = new Date('2027-01-05T23:59:59Z');
    const now = new Date('2027-01-05T12:00:00Z'); // Days 1..4 are closed; Day 5 is open

    const alternatingLogs = [
      { metricType: MetricType.STEPS, value: 4000, recordedAt: new Date('2027-01-01T10:00:00Z') },
      // Day 2 missed
      { metricType: MetricType.STEPS, value: 4500, recordedAt: new Date('2027-01-03T10:00:00Z') },
      // Day 4 missed
    ];

    const consecutiveSafe = evaluateParticipantLogs({
      logs: alternatingLogs,
      competitionId: 'dq-1',
      metricType: MetricType.STEPS,
      winCondition: WinCondition.MOST_IN_TIMEFRAME,
      targetValue: null,
      startTime: start,
      endTime: end,
      rules: competitionRulesConfigSchema.parse({
        cadence: 'NONE',
        timezone: 'UTC',
        eliminateOnMiss: true,
        maxMissedDays: 2,
        missCountMode: 'CONSECUTIVE',
      }),
      now,
      finalizeAllPeriods: false,
    });
    expect(consecutiveSafe.missedPeriods).toBe(2);
    expect(consecutiveSafe.maxConsecutiveMissedPeriods).toBe(1);
    expect(consecutiveSafe.isEliminated).toBe(false);

    const twoInARowLogs = [
      { metricType: MetricType.STEPS, value: 4000, recordedAt: new Date('2027-01-01T10:00:00Z') },
      // Day 2 missed
      // Day 3 missed
      { metricType: MetricType.STEPS, value: 5000, recordedAt: new Date('2027-01-04T10:00:00Z') },
    ];
    const consecutiveDq = evaluateParticipantLogs({
      logs: twoInARowLogs,
      competitionId: 'dq-1',
      metricType: MetricType.STEPS,
      winCondition: WinCondition.MOST_IN_TIMEFRAME,
      targetValue: null,
      startTime: start,
      endTime: end,
      rules: competitionRulesConfigSchema.parse({
        cadence: 'NONE',
        timezone: 'UTC',
        eliminateOnMiss: true,
        maxMissedDays: 2,
        missCountMode: 'CONSECUTIVE',
      }),
      now,
      finalizeAllPeriods: false,
    });
    expect(consecutiveDq.maxConsecutiveMissedPeriods).toBe(2);
    expect(consecutiveDq.isEliminated).toBe(true);

    const totalDq = evaluateParticipantLogs({
      logs: alternatingLogs,
      competitionId: 'dq-1',
      metricType: MetricType.STEPS,
      winCondition: WinCondition.MOST_IN_TIMEFRAME,
      targetValue: null,
      startTime: start,
      endTime: end,
      rules: competitionRulesConfigSchema.parse({
        cadence: 'NONE',
        timezone: 'UTC',
        eliminateOnMiss: true,
        maxMissedDays: 2,
        missCountMode: 'TOTAL',
      }),
      now,
      finalizeAllPeriods: false,
    });
    expect(totalDq.missedPeriods).toBe(2);
    expect(totalDq.isEliminated).toBe(true);
  });

  it('does not disqualify FIRST_TO_GOAL finishers after they finish', () => {
    const start = new Date('2027-01-01T00:00:00Z');
    const end = new Date('2027-01-06T23:59:59Z');
    const finishTime = new Date('2027-01-01T15:00:00Z');

    const res = evaluateParticipantLogs({
      logs: [{ metricType: MetricType.DISTANCE_KM, value: 10, recordedAt: finishTime }],
      competitionId: 'race-1',
      metricType: MetricType.DISTANCE_KM,
      winCondition: WinCondition.FIRST_TO_GOAL,
      targetValue: 10,
      startTime: start,
      endTime: end,
      rules: competitionRulesConfigSchema.parse({
        cadence: 'NONE',
        timezone: 'UTC',
        eliminateOnMiss: true,
        maxMissedDays: 2,
        missCountMode: 'TOTAL',
      }),
      now: new Date('2027-01-06T12:00:00Z'),
      finalizeAllPeriods: true,
    });
    expect(res.isEliminated).toBe(false);
    expect(res.goalCompletedAt).toEqual(finishTime);
    expect(res.missedPeriods).toBe(0);
  });

  it('supports CONSECUTIVE vs TOTAL and legacy gracePeriods on cadence challenges', () => {
    const start = new Date('2027-01-01T00:00:00Z');
    const end = new Date('2027-01-04T23:59:59Z');
    const logs = [
      { metricType: MetricType.REPS, value: 20, recordedAt: new Date('2027-01-01T10:00:00Z') },
      // Day 2 missed
      { metricType: MetricType.REPS, value: 20, recordedAt: new Date('2027-01-03T10:00:00Z') },
      // Day 4 missed
    ];

    const legacy = evaluateParticipantLogs({
      logs,
      competitionId: 'cad-1',
      metricType: MetricType.REPS,
      winCondition: WinCondition.LAST_STANDING,
      targetValue: null,
      startTime: start,
      endTime: end,
      rules: competitionRulesConfigSchema.parse({
        cadence: 'DAILY',
        timezone: 'UTC',
        progression: { type: 'FIXED', baseTarget: 15 },
        gracePeriods: 1,
        eliminateOnMiss: true,
      }),
      now: new Date('2027-01-05T12:00:00Z'),
      finalizeAllPeriods: true,
    });
    // Legacy default is TOTAL: 2 misses > gracePeriods(1) => eliminated
    expect(legacy.missedPeriods).toBe(2);
    expect(legacy.isEliminated).toBe(true);

    const consecutive = evaluateParticipantLogs({
      logs,
      competitionId: 'cad-1',
      metricType: MetricType.REPS,
      winCondition: WinCondition.DAILY_QUOTA_STREAK,
      targetValue: null,
      startTime: start,
      endTime: end,
      rules: competitionRulesConfigSchema.parse({
        cadence: 'DAILY',
        timezone: 'UTC',
        progression: { type: 'FIXED', baseTarget: 15 },
        maxMissedDays: 2,
        missCountMode: 'CONSECUTIVE',
      }),
      now: new Date('2027-01-05T12:00:00Z'),
      finalizeAllPeriods: true,
    });
    expect(consecutive.missedPeriods).toBe(2);
    expect(consecutive.maxConsecutiveMissedPeriods).toBe(1);
    expect(consecutive.isEliminated).toBe(false);

    const preview = previewCompetitionSchedule({
      startTime: start,
      endTime: end,
      metricType: MetricType.STEPS,
      winCondition: WinCondition.MOST_IN_TIMEFRAME,
      targetValue: 50000,
      rulesConfig: competitionRulesConfigSchema.parse({
        cadence: 'NONE',
        maxMissedDays: 3,
        missCountMode: 'CONSECUTIVE',
      }),
    });
    expect(preview.summaryText).toContain('DQ after 3 missed days in a row');
  });
});

describe('ServerSettings Password & Local JWT Helpers', () => {
  it('hashes and verifies scrypt passwords safely and rejects mismatches', () => {
    const hash = hashPassword('super-secret-pass-42');
    expect(hash.startsWith('scrypt$')).toBe(true);
    expect(verifyPassword('super-secret-pass-42', hash)).toBe(true);
    expect(verifyPassword('wrong-password', hash)).toBe(false);
    expect(verifyPassword('super-secret-pass-42', null)).toBe(false);
  });

  it('signs and verifies local HS256 access and refresh tokens with strict type check', async () => {
    const secret = 'test-local-jwt-secret-must-be-long-enough-12345';
    const access = await signLocalAccessToken(
      { id: 'u-123', username: 'noah', isAdmin: true },
      secret,
    );
    const refresh = await signLocalRefreshToken('u-123', secret);

    const verifiedAccess = await verifyLocalToken(access, secret, 'local_access');
    expect(verifiedAccess.sub).toBe('u-123');
    expect(verifiedAccess.is_admin).toBe(true);

    const verifiedRefresh = await verifyLocalToken(refresh, secret, 'local_refresh');
    expect(verifiedRefresh.sub).toBe('u-123');

    await expect(verifyLocalToken(refresh, secret, 'local_access')).rejects.toThrow();
    await expect(verifyLocalToken(access, 'wrong-secret', 'local_access')).rejects.toThrow();
  });
});
