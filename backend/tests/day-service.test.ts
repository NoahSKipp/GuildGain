import { describe, expect, it } from 'vitest';
import { addDays, dateIn, isZone, logDate, offsetMinutes, startOfDate } from '../src/services/day-service.js';
import { competitionRulesConfigSchema, generatePeriodSchedule } from '../src/services/rules-engine.js';

describe('dates', () => {
  it('finds midnight in a zone', () => {
    expect(startOfDate('2027-01-04', 'America/New_York').toISOString()).toBe('2027-01-04T05:00:00.000Z');
    expect(dateIn(new Date('2027-01-05T03:00:00Z'), 'America/New_York')).toBe('2027-01-04');
    expect(addDays('2026-12-31', 1)).toBe('2027-01-01');
  });

  it('knows offsets and real zone names', () => {
    expect(offsetMinutes(new Date('2027-01-04T00:00:00Z'), 'America/New_York')).toBe(-300);
    expect(offsetMinutes(new Date('2027-01-04T00:00:00Z'), 'Asia/Kathmandu')).toBe(345);
    expect(isZone('Europe/Berlin')).toBe(true);
    expect(isZone('UTC')).toBe(true);
    expect(isZone('+05:30')).toBe(false);
    expect(isZone('Nowhere/Town')).toBe(false);
    expect(isZone(undefined)).toBe(false);
  });

  it('prefers the date a log was stamped with', () => {
    const recordedAt = new Date('2027-01-05T03:00:00Z');
    expect(logDate({ localDate: null, recordedAt }, 'America/New_York')).toBe('2027-01-04');
    expect(logDate({ localDate: '2027-01-06', recordedAt }, 'America/New_York')).toBe('2027-01-06');
  });

  it('does not count a midnight end as another day', () => {
    const rules = competitionRulesConfigSchema.parse({
      cadence: 'DAILY', timezone: 'Europe/Berlin', progression: { type: 'FIXED', baseTarget: 10 },
    });
    const periods = generatePeriodSchedule(new Date('2027-01-03T23:00:00Z'), new Date('2027-01-10T23:00:00Z'), rules);
    expect(periods).toHaveLength(7);
    expect(periods.at(-1)!.startDateKey).toBe('2027-01-10');
  });
});
