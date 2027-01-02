import { z } from 'zod';
import { blankOrNullToUndefined, nullToUndefined } from '../lib/zod-helpers.js';
import { getLocalDateKey, keepWallClock } from './rules-engine.js';

const DAY = 86_400_000;
export const SUDDEN_DEATH_MAX_DAYS = 30;
/** Steps and distance come from the phone in the background, so late ones still get in. */
const SYNC_GRACE_MS = 3 * 3_600_000;

const loggedByHand = z.enum(['REPS', 'DURATION_SECONDS']);
const anyMetric = z.enum(['REPS', 'DURATION_SECONDS', 'STEPS', 'DISTANCE_KM']);
const exercise = blankOrNullToUndefined(z.string().trim().max(80));
const amount = z.number().positive().max(1_000_000);
const days = z.number().int().min(1);

/** What a player can suggest. Synced metrics arrive as day totals, so they only fit totals. */
export const ruleSchema = z.discriminatedUnion('type', [
  z.object({
    type: z.literal('MOST'),
    metricType: anyMetric,
    exercise,
    days: days.max(7),
    weekend: nullToUndefined(z.boolean().default(false)),
  }),
  z.object({ type: z.literal('FIRST_TO'), metricType: loggedByHand, exercise, target: amount, days: days.max(14) }),
  z.object({ type: z.literal('LONGEST'), metricType: loggedByHand, exercise, days: days.max(7) }),
  z.object({
    type: z.literal('SUDDEN_DEATH'),
    metricType: anyMetric,
    exercise,
    target: amount,
    step: z.number().positive().max(1_000_000),
  }),
  z.object({ type: z.literal('CUSTOM'), text: z.string().trim().min(3).max(200), days: days.max(14) }),
]);
export type PlayedRule = Exclude<z.infer<typeof ruleSchema>, { type: 'CUSTOM' }>;
export type TiebreakerRule = z.infer<typeof ruleSchema> | { type: 'SPLIT' };

const plural = (n: number, word: string) => `${n} ${word}${n === 1 ? '' : 's'}`;

function formatAmount(value: number, metricType: PlayedRule['metricType'], exerciseName?: string): string {
  const n = value.toLocaleString('en-US', { maximumFractionDigits: 2 });
  const of = exerciseName ? ` of ${exerciseName}` : '';
  switch (metricType) {
    case 'REPS':
      return `${n} reps${of}`;
    case 'DURATION_SECONDS':
      return `${n} seconds${of}`;
    case 'STEPS':
      return `${n} steps`;
    case 'DISTANCE_KM':
      return `${n} km${of}`;
  }
}

export function describeRule(rule: TiebreakerRule): string {
  switch (rule.type) {
    case 'SPLIT':
      return 'Split evenly, no tiebreaker';
    case 'CUSTOM':
      return `${rule.text} (${plural(rule.days, 'day')} to do it, then you vote on who won)`;
    case 'SUDDEN_DEATH':
      return `Sudden death: ${formatAmount(rule.target, rule.metricType, rule.exercise)} on day 1, ${rule.step.toLocaleString('en-US')} more every day, until one is left`;
    case 'FIRST_TO':
      return `First to ${formatAmount(rule.target, rule.metricType, rule.exercise)}, within ${plural(rule.days, 'day')}`;
    case 'LONGEST': {
      const of = rule.exercise ? ` of ${rule.exercise}` : '';
      const what = rule.metricType === 'REPS' ? `Most reps${of} in one go` : `Longest single ${rule.exercise ?? 'hold'}`;
      return `${what}, within ${plural(rule.days, 'day')}`;
    }
    case 'MOST': {
      const unit = { REPS: 'reps', DURATION_SECONDS: 'time', STEPS: 'steps', DISTANCE_KM: 'distance' }[rule.metricType];
      const of = rule.exercise && rule.metricType !== 'STEPS' ? ` of ${rule.exercise}` : '';
      return `Most ${unit}${of} ${rule.weekend ? 'over one weekend' : `in ${plural(rule.days, 'day')}`}`;
    }
  }
}

/** Midnight in [timezone], [offset] days after the day [from] falls on there. */
export function localMidnight(from: Date, timezone: string, offset: number): Date {
  const day = new Date(`${getLocalDateKey(from, timezone)}T00:00:00.000Z`).getTime() + offset * DAY;
  return keepWallClock(new Date(day), 'UTC', timezone);
}

export const daysOf = (rule: PlayedRule): number =>
  rule.type === 'SUDDEN_DEATH' ? SUDDEN_DEATH_MAX_DAYS : rule.type === 'MOST' && rule.weekend ? 2 : rule.days;

/** Starts at the next midnight, so nobody is caught asleep; a weekend one on the next Saturday. */
export function playStart(rule: PlayedRule, now: Date, timezone: string): Date {
  let offset = 1;
  if (rule.type === 'MOST' && rule.weekend) {
    const weekday = new Date(`${getLocalDateKey(now, timezone)}T00:00:00.000Z`).getUTCDay();
    offset = (6 - weekday + 7) % 7 || 7;
  }
  return localMidnight(now, timezone, offset);
}

export const playEnd = (rule: PlayedRule, start: Date, timezone: string): Date =>
  localMidnight(start, timezone, daysOf(rule));

export const graceMs = (rule: PlayedRule): number =>
  rule.metricType === 'STEPS' || rule.metricType === 'DISTANCE_KM' ? SYNC_GRACE_MS : 0;

export interface PlayLog {
  userId: string;
  value: number;
  recordedAt: Date;
  /** Which day of the play-off it was logged for, on the player's own calendar; 0 is the first. */
  day: number;
  /** Logged on the tiebreaker itself, so it counts whatever the exercise is called. */
  own: boolean;
  exerciseName: string | null;
}

export interface PlayState {
  standings: Array<{ userId: string; value: number; out: boolean }>;
  /** Sudden death: what today asks for. */
  todayTarget: number | null;
  /** Who won, or null while it is still going. Several mean it tied again. */
  winners: string[] | null;
}

/** Scores the play-off so far. It only depends on the logs and the time, so it can be rerun. */
export function scorePlay(
  rule: PlayedRule,
  players: string[],
  allLogs: PlayLog[],
  /** When each day has ended for the last player to finish it. */
  dayEnds: Date[],
  now: Date,
): PlayState {
  const end = dayEnds[daysOf(rule) - 1]!;
  const wanted = rule.metricType === 'STEPS' ? undefined : rule.exercise?.toLowerCase();
  const logs = allLogs
    .filter((l) => l.day >= 0 && l.day < daysOf(rule))
    .filter((l) => !wanted || l.own || (l.exerciseName?.toLowerCase().includes(wanted) ?? false))
    .sort((a, b) => a.recordedAt.getTime() - b.recordedAt.getTime());
  const over = now.getTime() >= end.getTime() + graceMs(rule);
  const round2 = (n: number) => Math.round(n * 100) / 100;
  const totals = (list: PlayLog[]) => {
    const sums = new Map(players.map((id) => [id, 0]));
    for (const l of list) if (sums.has(l.userId)) sums.set(l.userId, round2(sums.get(l.userId)! + l.value));
    return sums;
  };
  const best = (scores: Map<string, number>) => {
    const top = Math.max(...scores.values());
    // Nobody did anything: still tied.
    return top > 0 ? players.filter((id) => scores.get(id) === top) : players;
  };
  const table = (scores: Map<string, number>, out: (id: string) => boolean = () => false) =>
    players
      .map((userId) => ({ userId, value: scores.get(userId) ?? 0, out: out(userId) }))
      .sort((a, b) => Number(a.out) - Number(b.out) || b.value - a.value);

  if (rule.type === 'SUDDEN_DEATH') {
    let alive = players;
    for (let day = 0; day < SUDDEN_DEATH_MAX_DAYS; day++) {
      const to = dayEnds[day]!;
      const target = round2(rule.target + rule.step * day);
      const scores = totals(logs.filter((l) => l.day === day));
      if (now.getTime() < to.getTime() + graceMs(rule)) {
        return { standings: table(scores, (id) => !alive.includes(id)), todayTarget: target, winners: null };
      }
      const made = alive.filter((id) => scores.get(id)! >= target);
      if (made.length <= 1) {
        // All of the last ones missing the same day leaves them tied.
        const winners = made.length === 1 ? made : alive;
        return { standings: table(scores, (id) => !winners.includes(id)), todayTarget: null, winners };
      }
      alive = made;
    }
    return { standings: table(totals(logs), (id) => !alive.includes(id)), todayTarget: null, winners: alive };
  }

  if (rule.type === 'FIRST_TO') {
    const sums = new Map(players.map((id) => [id, 0]));
    let finishedAt: number | null = null;
    const first: string[] = [];
    for (const l of logs) {
      if (!sums.has(l.userId)) continue;
      const before = sums.get(l.userId)!;
      const after = round2(before + l.value);
      sums.set(l.userId, after);
      if (before < rule.target && after >= rule.target) {
        finishedAt ??= l.recordedAt.getTime();
        if (l.recordedAt.getTime() === finishedAt) first.push(l.userId);
      }
    }
    // Nobody got there in time: whoever came closest.
    return { standings: table(sums), todayTarget: null, winners: first.length > 0 ? first : over ? best(sums) : null };
  }

  const scores = rule.type === 'LONGEST' ? new Map(players.map((id) => [id, 0])) : totals(logs);
  if (rule.type === 'LONGEST') {
    for (const l of logs) {
      if (scores.has(l.userId)) scores.set(l.userId, Math.max(scores.get(l.userId)!, l.value));
    }
  }
  return { standings: table(scores), todayTarget: null, winners: over ? best(scores) : null };
}
