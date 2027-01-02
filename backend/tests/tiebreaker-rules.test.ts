import { describe, expect, it } from 'vitest';
import {
  describeRule,
  playEnd,
  playStart,
  ruleSchema,
  scorePlay,
  type PlayLog,
  type PlayedRule,
} from '../src/services/tiebreaker-rules.js';

const TZ = 'America/Bogota'; // UTC-5
const start = new Date('2027-01-05T05:00:00.000Z');
const hour = (n: number) => new Date(start.getTime() + n * 3_600_000);
const log = (userId: string, value: number, at: number, extra: Partial<PlayLog> = {}): PlayLog => ({
  userId, value, recordedAt: hour(at), day: Math.floor(at / 24), own: true, exerciseName: null, ...extra,
});
const dayEnds = Array.from({ length: 30 }, (_, i) => hour(24 * (i + 1)));
const score = (rule: PlayedRule, logs: PlayLog[], at: number) => scorePlay(rule, ['a', 'b', 'c'], logs, dayEnds, hour(at));
const rule = (raw: object) => ruleSchema.parse(raw) as PlayedRule;

describe('tiebreaker timing', () => {
  const most = rule({ type: 'MOST', metricType: 'REPS', days: 1 });
  it('starts at the next midnight in the challenge timezone', () => {
    expect(playStart(most, new Date('2027-01-05T03:00:00Z'), TZ)).toEqual(start);
    expect(playEnd(most, start, TZ)).toEqual(hour(24));
  });
  it('keeps to local days when the clocks change', () => {
    // Berlin skips an hour on 28 March 2027.
    const from = playStart(most, new Date('2027-03-27T12:00:00Z'), 'Europe/Berlin');
    expect(from.toISOString()).toBe('2027-03-27T23:00:00.000Z');
    expect(playEnd(most, from, 'Europe/Berlin').toISOString()).toBe('2027-03-28T22:00:00.000Z');
  });
  it('waits for the next whole weekend', () => {
    const weekend = rule({ type: 'MOST', metricType: 'STEPS', days: 2, weekend: true });
    for (const [now, want] of [['2027-01-06', '2027-01-09'], ['2027-01-09', '2027-01-16'], ['2027-01-08', '2027-01-09']]) {
      expect(playStart(weekend, new Date(`${now}T12:00:00Z`), 'UTC').toISOString()).toBe(`${want}T00:00:00.000Z`);
    }
  });
});

describe('tiebreaker scoring', () => {
  it('most: waits for the end, then the highest total wins', () => {
    const most = rule({ type: 'MOST', metricType: 'REPS', days: 1 });
    const logs = [log('a', 30, 1), log('b', 20, 2), log('b', 20, 3), log('c', 99, 25), log('c', 99, -1)];
    expect(score(most, logs, 23).winners).toBeNull();
    expect(score(most, logs, 24).winners).toEqual(['b']);
    expect(score(most, logs, 24).standings[0]).toEqual({ userId: 'b', value: 40, out: false });
  });
  it('most: a tie, or nobody doing anything, leaves them tied', () => {
    const most = rule({ type: 'MOST', metricType: 'REPS', days: 1 });
    expect(score(most, [log('a', 5, 1), log('b', 5, 2)], 24).winners).toEqual(['a', 'b']);
    expect(score(most, [], 24).winners).toEqual(['a', 'b', 'c']);
  });
  it('gives synced steps three hours to arrive', () => {
    const steps = rule({ type: 'MOST', metricType: 'STEPS', days: 1 });
    expect(score(steps, [log('a', 5, 1)], 26).winners).toBeNull();
    expect(score(steps, [log('a', 5, 1)], 27).winners).toEqual(['a']);
  });
  it('first to: ends the moment someone gets there, else the closest wins', () => {
    const first = rule({ type: 'FIRST_TO', metricType: 'REPS', target: 50, days: 2 });
    expect(score(first, [log('a', 49, 1)], 5).winners).toBeNull();
    expect(score(first, [log('a', 49, 1), log('b', 50, 4), log('a', 1, 3)], 5).winners).toEqual(['a']);
    expect(score(first, [log('a', 40, 1), log('b', 30, 1)], 48).winners).toEqual(['a']);
  });
  it('longest: one best effort counts, not the sum', () => {
    const plank = rule({ type: 'LONGEST', metricType: 'DURATION_SECONDS', exercise: 'plank', days: 1 });
    expect(score(plank, [log('a', 60, 1), log('a', 60, 2), log('b', 90, 3)], 24).winners).toEqual(['b']);
  });
  it('only counts other logs when the exercise matches', () => {
    const most = rule({ type: 'MOST', metricType: 'REPS', exercise: 'Pushup', days: 1 });
    const logs = [
      log('a', 10, 1, { own: false, exerciseName: 'Diamond pushups' }),
      log('b', 50, 1, { own: false, exerciseName: 'Squats' }),
      log('c', 5, 1, { exerciseName: 'anything' }),
    ];
    expect(score(most, logs, 24).winners).toEqual(['a']);
  });
  it('sudden death: knocks out whoever misses a day', () => {
    const death = rule({ type: 'SUDDEN_DEATH', metricType: 'REPS', target: 10, step: 5 });
    const day1 = [log('a', 10, 1), log('b', 12, 1)];
    expect(score(death, day1, 23)).toMatchObject({ winners: null, todayTarget: 10 });
    const second = score(death, [...day1, log('c', 100, 30)], 31);
    expect(second).toMatchObject({ winners: null, todayTarget: 15 });
    expect(second.standings.at(-1)).toEqual({ userId: 'c', value: 100, out: true });
    expect(score(death, [...day1, log('b', 15, 30)], 48).winners).toEqual(['b']);
    expect(score(death, day1, 48).winners).toEqual(['a', 'b']); // both missed day 2
    expect(score(death, [], 24).winners).toEqual(['a', 'b', 'c']);
  });
});

describe('tiebreaker suggestions', () => {
  it('refuses what cannot be played', () => {
    for (const bad of [
      { type: 'SPLIT' },
      { type: 'CUSTOM', text: ' ', days: 2 },
      { type: 'MOST', metricType: 'REPS', days: 0 },
      { type: 'LONGEST', metricType: 'STEPS', days: 1 },
      { type: 'FIRST_TO', metricType: 'REPS', days: 1 },
      { type: 'SUDDEN_DEATH', metricType: 'REPS', target: 10, step: 0 },
    ]) expect(ruleSchema.safeParse(bad).success, JSON.stringify(bad)).toBe(false);
  });
  it('reads like a sentence', () => {
    const say = (raw: object) => describeRule(ruleSchema.parse(raw));
    expect(say({ type: 'MOST', metricType: 'REPS', exercise: 'pushups', days: 1 })).toBe('Most reps of pushups in 1 day');
    expect(say({ type: 'MOST', metricType: 'STEPS', days: 2, weekend: true })).toBe('Most steps over one weekend');
    expect(say({ type: 'LONGEST', metricType: 'DURATION_SECONDS', exercise: 'plank', days: 3 })).toBe('Longest single plank, within 3 days');
  });
});
