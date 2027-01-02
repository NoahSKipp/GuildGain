import type { Calendar } from './calendar-service.js';
import { MetricType, type WinCondition } from '@prisma/client';
import { z } from 'zod';
import { blankOrNullToUndefined, nullToUndefined } from '../lib/zod-helpers.js';

const validTimeZone = blankOrNullToUndefined(
  z
    .string()
    .min(1)
    .max(64)
    .default('UTC')
    .refine(
      (tz) => {
        try {
          new Intl.DateTimeFormat('en-US', { timeZone: tz });
          return true;
        } catch {
          return false;
        }
      },
      { message: 'Invalid IANA timezone identifier' },
    ),
).transform((v) => v ?? 'UTC');

export const progressionConfigSchema = z.object({
  type: z.enum(['FIXED', 'LINEAR', 'STEP_UP', 'MULTIPLICATIVE', 'EXPLICIT_SCHEDULE']),
  baseTarget: z.number().positive().max(1_000_000),
  increment: nullToUndefined(z.number().min(-100_000).max(100_000).optional()),
  everyNPeriods: nullToUndefined(z.number().int().min(1).max(366).optional()),
  multiplier: nullToUndefined(z.number().min(0.1).max(10).optional()),
  maxTarget: nullToUndefined(z.number().positive().max(10_000_000).optional()),
  schedule: nullToUndefined(z.array(z.number().min(0).max(10_000_000)).min(1).max(366).optional()),
});

export const metricWeightSchema = z.object({
  metricType: z.nativeEnum(MetricType),
  exerciseFilter: blankOrNullToUndefined(z.string().trim().max(80)),
  pointsPerUnit: z.number().positive().max(10_000),
  label: blankOrNullToUndefined(z.string().trim().max(40)),
});

export const competitionRulesConfigSchema = z.object({
  version: nullToUndefined(z.literal(1).default(1)),
  unitLabel: blankOrNullToUndefined(z.string().trim().max(32)),
  exerciseFilter: blankOrNullToUndefined(z.string().trim().max(80)),
  timezone: validTimeZone,
  cadence: nullToUndefined(z.enum(['NONE', 'DAILY', 'WEEKLY', 'CUSTOM_DAYS']).default('NONE')),
  customPeriodDays: nullToUndefined(z.number().int().min(1).max(90).optional()),
  activeDaysOfWeek: nullToUndefined(z.array(z.number().int().min(1).max(7)).min(1).max(7).optional()),
  progression: nullToUndefined(progressionConfigSchema.optional()),
  carryOverMode: nullToUndefined(z.enum(['NONE', 'BANK_SURPLUS', 'ROLLOVER_DEFICIT']).default('NONE')),
  dailyCap: nullToUndefined(z.number().positive().max(10_000_000).optional()),
  gracePeriods: nullToUndefined(z.number().int().min(0).max(30).default(0)),
  eliminateOnMiss: nullToUndefined(z.boolean().default(false)),
  maxMissedDays: nullToUndefined(z.number().int().min(1).max(365).optional()),
  missCountMode: nullToUndefined(z.enum(['TOTAL', 'CONSECUTIVE']).default('TOTAL')),
  weekendMultiplier: nullToUndefined(z.number().min(0.1).max(10).optional()),
  metricWeights: nullToUndefined(z.array(metricWeightSchema).min(1).max(12).optional()),
});

export type ProgressionConfig = z.infer<typeof progressionConfigSchema>;
export type MetricWeightConfig = z.infer<typeof metricWeightSchema>;
export type CompetitionRulesConfig = z.infer<typeof competitionRulesConfigSchema>;

export interface PeriodWindow {
  periodIndex: number; // 0-based
  periodNumber: number; // 1-based
  startDateKey: string; // YYYY-MM-DD in rules.timezone
  endDateKey: string; // YYYY-MM-DD inclusive
  label: string;
  target: number;
}

export interface ScheduleCheckpoint {
  periodNumber: number;
  label: string;
  target: number;
}

export interface SchedulePreview {
  totalPeriods: number;
  cumulativeTarget: number;
  checkpoints: ScheduleCheckpoint[];
  summaryText: string;
}

export interface CurrentPeriodInfo {
  periodNumber: number;
  totalPeriods: number;
  label: string;
  target: number;
  effectiveTarget: number;
  myValue: number;
  cumulativeTarget: number;
  startDateKey: string;
  endDateKey: string;
}

export interface ParticipantRuleEvaluation {
  totalScore: number;
  completedPeriods: number;
  missedPeriods: number;
  consecutiveMissedPeriods: number;
  maxConsecutiveMissedPeriods: number;
  isEliminated: boolean;
  currentPeriodIndex: number | null;
  currentPeriodNumber: number | null;
  totalPeriods: number;
  currentPeriodLabel: string | null;
  currentPeriodTarget: number | null;
  effectiveCurrentTarget: number | null;
  currentPeriodValue: number;
  cumulativeTarget: number | null;
  goalCompletedAt: Date | null;
}

export interface EvaluatableLog {
  /** The date the log was made on, where the player was. */
  localDate?: string | null;
  metricType: MetricType;
  value: number;
  recordedAt: Date;
  metadata?: unknown;
  competitionId?: string | null;
}

const MAX_PERIODS = 400;
const MS_PER_DAY = 86_400_000;

export function parseRulesConfig(raw: unknown): CompetitionRulesConfig | null {
  if (!raw || typeof raw !== 'object') return null;
  const parsed = competitionRulesConfigSchema.safeParse(raw);
  return parsed.success ? parsed.data : null;
}

export function getDisqualificationThreshold(
  winCondition: WinCondition,
  rules: CompetitionRulesConfig | null | undefined,
): number | null {
  if (!rules) return winCondition === 'LAST_STANDING' ? 1 : null;
  if (rules.maxMissedDays != null) return rules.maxMissedDays;
  if (winCondition === 'LAST_STANDING' || rules.eliminateOnMiss) {
    return (rules.gracePeriods ?? 0) + 1;
  }
  return null;
}

export function formatDisqualificationSummary(
  winCondition: WinCondition,
  rules: CompetitionRulesConfig | null | undefined,
): string | null {
  const threshold = getDisqualificationThreshold(winCondition, rules);
  if (threshold == null) return null;
  const isPeriod =
    rules != null &&
    rules.cadence !== 'NONE' &&
    rules.cadence !== 'DAILY';
  const unitSingular = isPeriod ? (rules?.cadence === 'WEEKLY' ? 'week' : 'period') : 'day';
  const unitPlural = `${unitSingular}s`;
  if (threshold === 1) {
    return `DQ on 1st missed ${unitSingular}`;
  }
  const modeSuffix = rules?.missCountMode === 'CONSECUTIVE' ? 'in a row' : 'total';
  return `DQ after ${threshold} missed ${unitPlural} ${modeSuffix}`;
}

// Building a formatter costs far more than using one, and this runs for every log.
const dateFormatters = new Map<string, Intl.DateTimeFormat>();

function zoneOffsetMs(date: Date, timeZone: string): number {
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone, hourCycle: 'h23', year: 'numeric', month: 'numeric', day: 'numeric',
    hour: 'numeric', minute: 'numeric', second: 'numeric',
  }).formatToParts(date);
  const part = (type: string) => Number(parts.find((p) => p.type === type)!.value);
  const wall = Date.UTC(part('year'), part('month') - 1, part('day'), part('hour'), part('minute'), part('second'));
  return wall - Math.floor(date.getTime() / 1000) * 1000;
}

/** The moment when clocks in [to] read what clocks in [from] read at [date]. */
export function keepWallClock(date: Date, from: string, to: string): Date {
  const wall = date.getTime() + zoneOffsetMs(date, from);
  const guess = new Date(wall - zoneOffsetMs(date, to));
  return new Date(wall - zoneOffsetMs(guess, to)); // again, in case the offset changed in between
}

export function getLocalDateKey(date: Date, timeZone: string): string {
  let formatter = dateFormatters.get(timeZone);
  if (!formatter) {
    formatter = new Intl.DateTimeFormat('en-CA', {
      timeZone,
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
    });
    dateFormatters.set(timeZone, formatter);
  }
  const parts = formatter.formatToParts(date);
  const year = parts.find((p) => p.type === 'year')?.value ?? '1970';
  const month = parts.find((p) => p.type === 'month')?.value ?? '01';
  const day = parts.find((p) => p.type === 'day')?.value ?? '01';
  return `${year}-${month}-${day}`;
}

function dateKeyToUtcMs(key: string): number {
  const [y, m, d] = key.split('-').map(Number);
  return Date.UTC(y!, (m ?? 1) - 1, d ?? 1);
}

function utcMsToDateKey(ms: number): string {
  const dt = new Date(ms);
  const y = dt.getUTCFullYear();
  const m = String(dt.getUTCMonth() + 1).padStart(2, '0');
  const d = String(dt.getUTCDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

function isoWeekdayFromDateKey(key: string): number {
  const dow = new Date(dateKeyToUtcMs(key)).getUTCDay();
  return dow === 0 ? 7 : dow;
}

function round2(n: number): number {
  return Number(n.toFixed(2));
}

function computeTargetForIndex(
  index: number,
  progression: ProgressionConfig | undefined,
  fallbackTarget?: number | null,
): number {
  if (!progression) {
    return round2(Math.max(0, fallbackTarget ?? 0));
  }

  let raw: number;
  switch (progression.type) {
    case 'FIXED':
      raw = progression.baseTarget;
      break;
    case 'LINEAR':
      raw = progression.baseTarget + (progression.increment ?? 0) * index;
      break;
    case 'STEP_UP': {
      const stepEvery = Math.max(1, progression.everyNPeriods ?? 7);
      raw = progression.baseTarget + (progression.increment ?? 0) * Math.floor(index / stepEvery);
      break;
    }
    case 'MULTIPLICATIVE':
      raw = progression.baseTarget * Math.pow(progression.multiplier ?? 1.05, index);
      break;
    case 'EXPLICIT_SCHEDULE': {
      const sched = progression.schedule ?? [progression.baseTarget];
      raw = sched[Math.min(index, sched.length - 1)] ?? progression.baseTarget;
      break;
    }
    default:
      raw = progression.baseTarget;
  }

  const nonNegative = Math.max(0, raw);
  const capped =
    progression.maxTarget != null ? Math.min(nonNegative, progression.maxTarget) : nonNegative;
  return round2(capped);
}

/** The last date a challenge covers: an end at midnight belongs to the day before. */
export function lastDateKey(startTime: Date, endTime: Date, timeZone: string): string {
  return getLocalDateKey(new Date(Math.max(startTime.getTime(), endTime.getTime() - 1)), timeZone);
}

export function generatePeriodSchedule(
  startTime: Date,
  endTime: Date,
  rules: CompetitionRulesConfig,
  fallbackTarget?: number | null,
): PeriodWindow[] {
  if (rules.cadence === 'NONE') return [];

  const tz = rules.timezone || 'UTC';
  return scheduleBetween(
    getLocalDateKey(startTime, tz),
    lastDateKey(startTime, endTime, tz),
    rules,
    fallbackTarget,
  );
}

/** The periods from one calendar date to another, both included. */
export function scheduleBetween(
  startKey: string,
  endKey: string,
  rules: CompetitionRulesConfig,
  fallbackTarget?: number | null,
): PeriodWindow[] {
  if (rules.cadence === 'NONE') return [];
  const startMs = dateKeyToUtcMs(startKey);
  const endMs = dateKeyToUtcMs(endKey);
  if (endMs < startMs) return [];

  const periods: PeriodWindow[] = [];

  if (rules.cadence === 'DAILY') {
    const activeSet =
      rules.activeDaysOfWeek && rules.activeDaysOfWeek.length > 0
        ? new Set(rules.activeDaysOfWeek)
        : null;
    for (let cursorMs = startMs; cursorMs <= endMs && periods.length < MAX_PERIODS; cursorMs += MS_PER_DAY) {
      const key = utcMsToDateKey(cursorMs);
      if (activeSet && !activeSet.has(isoWeekdayFromDateKey(key))) {
        continue;
      }
      const idx = periods.length;
      periods.push({
        periodIndex: idx,
        periodNumber: idx + 1,
        startDateKey: key,
        endDateKey: key,
        label: `Day ${idx + 1}`,
        target: computeTargetForIndex(idx, rules.progression, fallbackTarget),
      });
    }
    return periods;
  }

  const spanDays =
    rules.cadence === 'WEEKLY' ? 7 : Math.max(1, rules.customPeriodDays ?? 7);
  const labelPrefix = rules.cadence === 'WEEKLY' ? 'Week' : 'Period';

  for (
    let cursorMs = startMs;
    cursorMs <= endMs && periods.length < MAX_PERIODS;
    cursorMs += spanDays * MS_PER_DAY
  ) {
    const periodEndMs = Math.min(endMs, cursorMs + (spanDays - 1) * MS_PER_DAY);
    const idx = periods.length;
    periods.push({
      periodIndex: idx,
      periodNumber: idx + 1,
      startDateKey: utcMsToDateKey(cursorMs),
      endDateKey: utcMsToDateKey(periodEndMs),
      label: `${labelPrefix} ${idx + 1}`,
      target: computeTargetForIndex(idx, rules.progression, fallbackTarget),
    });
  }

  return periods;
}

function buildSummaryText(
  rules: CompetitionRulesConfig | null | undefined,
  winCondition: WinCondition,
  totalPeriods: number,
  cumulativeTarget: number,
  unit: string,
): string {
  const dqSummary = formatDisqualificationSummary(winCondition, rules);
  const dqSuffix = dqSummary ? ` · ${dqSummary}` : '';

  if (!rules || rules.cadence === 'NONE' || totalPeriods === 0) {
    const base = unit
      ? `Total target: ${cumulativeTarget.toLocaleString('en-US')} ${unit}`
      : 'Single timeframe challenge';
    return `${base}${dqSuffix}`;
  }
  const unitSuffix = unit ? ` ${unit}` : '';
  const cadenceLabel =
    rules.cadence === 'DAILY'
      ? rules.activeDaysOfWeek && rules.activeDaysOfWeek.length < 7
        ? `${totalPeriods} active days`
        : `${totalPeriods} days`
      : rules.cadence === 'WEEKLY'
        ? `${totalPeriods} weeks`
        : `${totalPeriods} periods`;

  const prog = rules.progression;
  if (!prog) {
    return `${cadenceLabel} · ${cumulativeTarget.toLocaleString('en-US')}${unitSuffix} total${dqSuffix}`;
  }

  if (prog.type === 'LINEAR') {
    const inc = prog.increment ?? 0;
    const sign = inc >= 0 ? '+' : '';
    return `${cadenceLabel} · starts at ${prog.baseTarget}${unitSuffix}, ${sign}${inc}/period (${cumulativeTarget.toLocaleString('en-US')}${unitSuffix} total)${dqSuffix}`;
  }
  if (prog.type === 'STEP_UP') {
    return `${cadenceLabel} · starts at ${prog.baseTarget}${unitSuffix}, +${prog.increment ?? 0} every ${prog.everyNPeriods ?? 7} periods${dqSuffix}`;
  }
  if (prog.type === 'MULTIPLICATIVE') {
    return `${cadenceLabel} · starts at ${prog.baseTarget}${unitSuffix}, ×${prog.multiplier ?? 1.05}/period${dqSuffix}`;
  }
  if (prog.type === 'FIXED') {
    return `${cadenceLabel} · ${prog.baseTarget.toLocaleString('en-US')}${unitSuffix} per period${dqSuffix}`;
  }
  return `${cadenceLabel} · custom schedule (${cumulativeTarget.toLocaleString('en-US')}${unitSuffix} total)${dqSuffix}`;
}

export function previewCompetitionSchedule(params: {
  startTime: Date;
  endTime: Date;
  metricType: MetricType;
  winCondition: WinCondition;
  targetValue?: number | null;
  unitLabel?: string | null;
  rulesConfig?: CompetitionRulesConfig | null;
  /** The dates of a challenge on personal days; its instants can span one more. */
  dates?: { startDate: string; endDate: string } | null;
}): SchedulePreview {
  const unit = params.unitLabel?.trim() || params.rulesConfig?.unitLabel?.trim() || '';
  if (!params.rulesConfig || params.rulesConfig.cadence === 'NONE') {
    const total = round2(params.targetValue ?? 0);
    return {
      totalPeriods: 0,
      cumulativeTarget: total,
      checkpoints: total > 0 ? [{ periodNumber: 1, label: 'Target', target: total }] : [],
      summaryText: buildSummaryText(params.rulesConfig, params.winCondition, 0, total, unit),
    };
  }

  const periods = params.dates
    ? scheduleBetween(params.dates.startDate, params.dates.endDate, params.rulesConfig, params.targetValue)
    : generatePeriodSchedule(params.startTime, params.endTime, params.rulesConfig, params.targetValue);
  const cumulativeTarget = round2(periods.reduce((sum, p) => sum + p.target, 0));

  const candidateIndices = new Set<number>();
  if (periods.length > 0) {
    candidateIndices.add(0);
    if (periods.length >= 7) candidateIndices.add(6);
    if (periods.length >= 30) candidateIndices.add(29);
    if (periods.length >= 3) candidateIndices.add(Math.floor((periods.length - 1) / 2));
    candidateIndices.add(periods.length - 1);
  }

  const checkpoints = [...candidateIndices]
    .sort((a, b) => a - b)
    .slice(0, 5)
    .map((idx) => {
      const p = periods[idx]!;
      return {
        periodNumber: p.periodNumber,
        label: p.label,
        target: p.target,
      };
    });

  return {
    totalPeriods: periods.length,
    cumulativeTarget,
    checkpoints,
    summaryText: buildSummaryText(
      params.rulesConfig,
      params.winCondition,
      periods.length,
      cumulativeTarget,
      unit,
    ),
  };
}

export function logMatchesExercise(
  log: EvaluatableLog,
  exerciseFilter: string | undefined,
  competitionId: string,
): boolean {
  if (!exerciseFilter || exerciseFilter.trim().length === 0) return true;
  if (log.competitionId === competitionId) {
    const meta = log.metadata as Record<string, unknown> | null | undefined;
    const rawName = typeof meta?.exerciseName === 'string' ? meta.exerciseName.trim() : '';
    if (!rawName) return true;
  }
  const meta = log.metadata as Record<string, unknown> | null | undefined;
  const name = typeof meta?.exerciseName === 'string' ? meta.exerciseName.toLowerCase() : '';
  return name.includes(exerciseFilter.trim().toLowerCase());
}

export function evaluateParticipantLogs(params: {
  logs: EvaluatableLog[];
  competitionId: string;
  metricType: MetricType;
  winCondition: WinCondition;
  targetValue: number | null;
  startTime: Date;
  endTime: Date;
  rules: CompetitionRulesConfig | null;
  now?: Date;
  finalizeAllPeriods?: boolean;
  /** This player's own dates; without it everyone shares the challenge's clock. */
  calendar?: Calendar;
}): ParticipantRuleEvaluation {
  const {
    logs,
    competitionId,
    metricType,
    winCondition,
    targetValue,
    startTime,
    endTime,
    rules,
    finalizeAllPeriods = false,
    calendar,
  } = params;
  const now = params.now ?? new Date();
  const tz = calendar?.zone ?? (rules?.timezone || 'UTC');
  const startKey = calendar?.startDate ?? getLocalDateKey(startTime, tz);
  const endKey = calendar?.endDate ?? lastDateKey(startTime, endTime, tz);
  const todayKey = calendar?.today ?? getLocalDateKey(now, tz);

  // Filter eligible logs inside [startTime, endTime] and compute per-day contribution
  const dailyTotals = new Map<string, number>();
  const weightedLogs: Array<{ dateKey: string; recordedAt: Date; points: number }> = [];

  for (const log of logs) {
    if (log.recordedAt < startTime) continue;
    const dateKey = calendar ? (log.localDate ?? getLocalDateKey(log.recordedAt, tz)) : getLocalDateKey(log.recordedAt, tz);
    if (calendar ? dateKey < startKey || dateKey > endKey : log.recordedAt > endTime) continue;
    if (log.competitionId != null && log.competitionId !== competitionId) continue;

    let points = 0;
    if (winCondition === 'MULTI_METRIC_POINTS' && rules?.metricWeights?.length) {
      for (const w of rules.metricWeights) {
        if (w.metricType !== log.metricType) continue;
        if (!logMatchesExercise(log, w.exerciseFilter, competitionId)) continue;
        points += log.value * w.pointsPerUnit;
      }
      if (points <= 0) continue;
    } else {
      if (log.metricType !== metricType) continue;
      if (!logMatchesExercise(log, rules?.exerciseFilter, competitionId)) continue;
      points = log.value;
    }

    if (rules?.weekendMultiplier && rules.weekendMultiplier !== 1) {
      const dow = isoWeekdayFromDateKey(dateKey);
      if (dow === 6 || dow === 7) {
        points *= rules.weekendMultiplier;
      }
    }

    weightedLogs.push({ dateKey, recordedAt: log.recordedAt, points });
    dailyTotals.set(dateKey, (dailyTotals.get(dateKey) ?? 0) + points);
  }

  // Apply daily cap cleanly per local day
  if (rules?.dailyCap != null) {
    for (const [k, sum] of dailyTotals.entries()) {
      if (sum > rules.dailyCap) {
        dailyTotals.set(k, rules.dailyCap);
      }
    }
  }

  const totalScore = round2([...dailyTotals.values()].reduce((acc, v) => acc + v, 0));

  const hasPeriodRules =
    rules != null &&
    (rules.cadence !== 'NONE' ||
      winCondition === 'DAILY_QUOTA_STREAK' ||
      winCondition === 'LAST_STANDING');

  if (!hasPeriodRules || !rules || rules.cadence === 'NONE') {
    let goalCompletedAt: Date | null = null;
    if (targetValue != null && targetValue > 0 && totalScore >= targetValue) {
      const sorted = [...weightedLogs].sort((a, b) => a.recordedAt.getTime() - b.recordedAt.getTime());
      const runningByDay = new Map<string, number>();
      let runningTotal = 0;
      for (const entry of sorted) {
        const prevDay = runningByDay.get(entry.dateKey) ?? 0;
        const nextDay =
          rules?.dailyCap != null ? Math.min(rules.dailyCap, prevDay + entry.points) : prevDay + entry.points;
        runningTotal += nextDay - prevDay;
        runningByDay.set(entry.dateKey, nextDay);
        if (runningTotal + 1e-6 >= targetValue) {
          goalCompletedAt = entry.recordedAt;
          break;
        }
      }
    }

    const dqThreshold = getDisqualificationThreshold(winCondition, rules);
    let completedDays = 0;
    let missedDays = 0;
    let consecutiveMissed = 0;
    let maxConsecutiveMissed = 0;
    let isEliminated = false;

    if (dqThreshold != null && rules != null) {
      const startMs = dateKeyToUtcMs(startKey);
      const endMs = dateKeyToUtcMs(endKey);
      const activeSet =
        rules.activeDaysOfWeek && rules.activeDaysOfWeek.length > 0
          ? new Set(rules.activeDaysOfWeek)
          : null;
      const stopAtGoalFinish =
        (winCondition === 'FIRST_TO_GOAL' || winCondition === 'GOAL_COMPLETION') &&
        goalCompletedAt != null;
      const goalCompletedKey = stopAtGoalFinish
        ? weightedLogs.find((e) => e.recordedAt === goalCompletedAt)!.dateKey
        : null;
      const missMode = rules.missCountMode ?? 'TOTAL';

      let dayCount = 0;
      for (
        let cursorMs = startMs;
        cursorMs <= endMs && dayCount < MAX_PERIODS;
        cursorMs += MS_PER_DAY
      ) {
        const dateKey = utcMsToDateKey(cursorMs);
        if (goalCompletedKey != null && dateKey > goalCompletedKey) {
          break;
        }
        if (activeSet && !activeSet.has(isoWeekdayFromDateKey(dateKey))) {
          continue;
        }
        dayCount++;

        const isClosed = finalizeAllPeriods || dateKey < todayKey;
        const hasContribution = (dailyTotals.get(dateKey) ?? 0) > 0;

        if (hasContribution) {
          completedDays++;
          consecutiveMissed = 0;
        } else if (isClosed && !calendar?.skipped.has(dateKey)) {
          missedDays++;
          consecutiveMissed++;
          if (consecutiveMissed > maxConsecutiveMissed) {
            maxConsecutiveMissed = consecutiveMissed;
          }
          const countToCheck = missMode === 'CONSECUTIVE' ? maxConsecutiveMissed : missedDays;
          if (countToCheck >= dqThreshold) {
            isEliminated = true;
            // Eliminated before reaching goal date: nullify retroactive completion
            if (goalCompletedKey != null && dateKey < goalCompletedKey) {
              goalCompletedAt = null;
            }
            break;
          }
        }
      }
    }

    return {
      totalScore,
      completedPeriods: completedDays,
      missedPeriods: missedDays,
      consecutiveMissedPeriods: consecutiveMissed,
      maxConsecutiveMissedPeriods: maxConsecutiveMissed,
      isEliminated,
      currentPeriodIndex: null,
      currentPeriodNumber: null,
      totalPeriods: 0,
      currentPeriodLabel: null,
      currentPeriodTarget: null,
      effectiveCurrentTarget: null,
      currentPeriodValue: round2(dailyTotals.get(todayKey) ?? 0),
      cumulativeTarget: targetValue,
      goalCompletedAt,
    };
  }

  const periods = calendar
    ? scheduleBetween(startKey, endKey, rules, targetValue)
    : generatePeriodSchedule(startTime, endTime, rules, targetValue);
  // A period made up only of dates the player never had cannot be missed.
  const neverHad = (period: PeriodWindow) => {
    for (let ms = dateKeyToUtcMs(period.startDateKey); ms <= dateKeyToUtcMs(period.endDateKey); ms += MS_PER_DAY) {
      if (!calendar?.skipped.has(utcMsToDateKey(ms))) return false;
    }
    return true;
  };
  const cumulativeTarget = round2(periods.reduce((sum, p) => sum + p.target, 0));
  const dqThreshold = getDisqualificationThreshold(winCondition, rules);
  const missMode = rules.missCountMode ?? 'TOTAL';

  let bank = 0;
  let deficit = 0;
  let completedPeriods = 0;
  let missedPeriods = 0;
  let consecutiveMissed = 0;
  let maxConsecutiveMissed = 0;
  let isEliminated = false;

  let currentPeriodIndex: number | null = null;
  let currentPeriodNumber: number | null = null;
  let currentPeriodLabel: string | null = null;
  let currentPeriodTarget: number | null = null;
  let effectiveCurrentTarget: number | null = null;
  let currentPeriodValue = 0;

  for (const period of periods) {
    let periodValue = 0;
    if (period.startDateKey === period.endDateKey) {
      periodValue = dailyTotals.get(period.startDateKey) ?? 0;
    } else {
      for (const [dateKey, dayVal] of dailyTotals.entries()) {
        if (dateKey >= period.startDateKey && dateKey <= period.endDateKey) {
          periodValue += dayVal;
        }
      }
    }
    periodValue = round2(periodValue);

    const effectiveTarget =
      rules.carryOverMode === 'ROLLOVER_DEFICIT'
        ? round2(period.target + deficit)
        : period.target;

    const available =
      rules.carryOverMode === 'BANK_SURPLUS'
        ? round2(periodValue + bank)
        : periodValue;

    const isCurrent = todayKey >= period.startDateKey && todayKey <= period.endDateKey;
    const isClosed = finalizeAllPeriods || period.endDateKey < todayKey;
    const metQuota = available + 1e-6 >= effectiveTarget;

    if (isCurrent) {
      currentPeriodIndex = period.periodIndex;
      currentPeriodNumber = period.periodNumber;
      currentPeriodLabel = period.label;
      currentPeriodTarget = period.target;
      effectiveCurrentTarget =
        rules.carryOverMode === 'BANK_SURPLUS'
          ? round2(Math.max(0, period.target - bank))
          : effectiveTarget;
      currentPeriodValue = periodValue;
    }

    if (metQuota) {
      completedPeriods++;
      consecutiveMissed = 0;
      if (rules.carryOverMode === 'BANK_SURPLUS') {
        bank = round2(available - effectiveTarget);
      }
      if (rules.carryOverMode === 'ROLLOVER_DEFICIT') {
        deficit = 0;
      }
    } else if (isClosed && !neverHad(period)) {
      missedPeriods++;
      consecutiveMissed++;
      if (consecutiveMissed > maxConsecutiveMissed) {
        maxConsecutiveMissed = consecutiveMissed;
      }
      if (rules.carryOverMode === 'BANK_SURPLUS') {
        bank = 0;
      }
      if (rules.carryOverMode === 'ROLLOVER_DEFICIT') {
        deficit = round2(Math.max(0, effectiveTarget - periodValue));
      }
      if (dqThreshold != null) {
        const countToCheck = missMode === 'CONSECUTIVE' ? maxConsecutiveMissed : missedPeriods;
        if (countToCheck >= dqThreshold) {
          isEliminated = true;
        }
      }
    } else if (isCurrent) {
      // Open period not yet met: don't count as missed while still in progress
      if (rules.carryOverMode === 'BANK_SURPLUS') {
        // leave bank intact for preview
      }
    }
  }

  // If competition hasn't started yet or just ended, provide helpful current period fallback
  if (currentPeriodIndex === null && periods.length > 0) {
    const firstOrLast = todayKey < periods[0]!.startDateKey ? periods[0]! : periods[periods.length - 1]!;
    currentPeriodIndex = firstOrLast.periodIndex;
    currentPeriodNumber = firstOrLast.periodNumber;
    currentPeriodLabel = firstOrLast.label;
    currentPeriodTarget = firstOrLast.target;
    effectiveCurrentTarget = firstOrLast.target;
    currentPeriodValue = round2(dailyTotals.get(firstOrLast.startDateKey) ?? 0);
  }

  const goalCompletedAt =
    !isEliminated && cumulativeTarget > 0 && totalScore + 1e-6 >= cumulativeTarget ? now : null;

  return {
    totalScore,
    completedPeriods,
    missedPeriods,
    consecutiveMissedPeriods: consecutiveMissed,
    maxConsecutiveMissedPeriods: maxConsecutiveMissed,
    isEliminated,
    currentPeriodIndex,
    currentPeriodNumber,
    totalPeriods: periods.length,
    currentPeriodLabel,
    currentPeriodTarget,
    effectiveCurrentTarget,
    currentPeriodValue,
    cumulativeTarget,
    goalCompletedAt,
  };
}
