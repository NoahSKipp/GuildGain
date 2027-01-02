import type { Calendar } from './calendar-service.js';
import { logDate } from './day-service.js';
import {
  type CompetitionStatus,
  type MetricType,
  type WinCondition,
} from '@prisma/client';
import {
  type CompetitionRulesConfig,
  type CurrentPeriodInfo,
  getLocalDateKey,
  lastDateKey,
  parseRulesConfig,
} from './rules-engine.js';

export type CompetitionAnalyticsMode = 'SOLO' | 'HEAD_TO_HEAD' | 'GROUP';

export interface AnalyticsParticipantInput {
  userId: string;
  username: string;
  displayName: string;
  avatarUrl: string | null;
  level: number;
  currentValue: number;
  completedPeriods: number;
  missedPeriods: number;
  isEliminated: boolean;
  rank: number;
  xpAwarded: number;
}

export interface AnalyticsLogInput {
  id: string;
  userId: string;
  metricType: MetricType;
  value: number;
  source: string;
  metadata?: unknown;
  recordedAt: Date;
  localDate?: string | null;
  competitionId?: string | null;
}

export interface AnalyticsCompetitionInput {
  id: string;
  metricType: MetricType;
  winCondition: WinCondition;
  targetValue: number | null;
  unitLabel: string | null;
  startTime: Date;
  endTime: Date;
  status: CompetitionStatus;
  rulesConfig: unknown;
}

export interface CompetitionTimeProgress {
  elapsedPct: number;
  elapsedDays: number;
  totalDays: number;
  daysRemaining: number;
  dayLabel: string;
}

export interface ParticipantAnalytics {
  userId: string;
  todayValue: number;
  dailyAvg: number;
  peakDay: number;
  activeDays: number;
  goalPct: number;
  shareOfLeaderPct: number;
  gapToLeader: number;
  paceProjectedTotal: number;
  onTrackForGoal: boolean | null;
}

export interface DailySeriesPoint {
  dateKey: string;
  label: string;
  dayNumber: number;
  dailyTarget: number | null;
  values: Record<string, number>;
  cumulative: Record<string, number>;
}

export interface BreakdownRow {
  key: string;
  label: string;
  category: 'TODAY' | 'TOTAL' | 'CONSISTENCY' | 'PEAK' | 'METRIC';
  leftValue: number;
  rightValue: number;
  maxValue: number;
  capValue: number | null;
  metricType: MetricType;
  unitLabel: string | null;
}

export interface HeadToHeadAnalytics {
  leftUserId: string;
  rightUserId: string;
  leftTodayValue: number;
  rightTodayValue: number;
  leftGoalPct: number;
  rightGoalPct: number;
  seriesRecord: {
    leftWins: number;
    rightWins: number;
    ties: number;
  };
  winOutlook: {
    leftPct: number;
    rightPct: number;
    label: string;
  };
  leadSummary: string;
  breakdownRows: BreakdownRow[];
}

export interface CompetitionFeedItem {
  id: string;
  userId: string;
  displayName: string;
  username: string;
  avatarUrl: string | null;
  metricType: MetricType;
  value: number;
  exerciseName: string | null;
  source: string;
  recordedAt: string;
}

export interface CompetitionAnalytics {
  mode: CompetitionAnalyticsMode;
  viewerUserId: string;
  timeProgress: CompetitionTimeProgress;
  participants: ParticipantAnalytics[];
  dailySeries: DailySeriesPoint[];
  headToHead: HeadToHeadAnalytics | null;
  recentFeed: CompetitionFeedItem[];
}

const MS_PER_DAY = 86_400_000;

function round2(n: number): number {
  return Number(n.toFixed(2));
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

function shortWeekdayLabel(dateKey: string): string {
  const dt = new Date(dateKeyToUtcMs(dateKey));
  return dt.toLocaleDateString('en-US', { weekday: 'short', timeZone: 'UTC' });
}

function isWeekendDateKey(dateKey: string): boolean {
  const dow = new Date(dateKeyToUtcMs(dateKey)).getUTCDay();
  return dow === 0 || dow === 6;
}

function extractExerciseName(metadata: unknown): string | null {
  if (!metadata || typeof metadata !== 'object') return null;
  const raw = (metadata as Record<string, unknown>).exerciseName;
  return typeof raw === 'string' && raw.trim().length > 0 ? raw.trim() : null;
}

function matchesExerciseFilter(metadata: unknown, filter?: string | null): boolean {
  const cleanFilter = filter?.trim().toLowerCase();
  if (!cleanFilter) return true;
  const name = extractExerciseName(metadata)?.toLowerCase() ?? '';
  return name.includes(cleanFilter);
}

function formatCompactValue(value: number, metricType: MetricType, unitLabel?: string | null): string {
  const custom = unitLabel?.trim();
  if (custom) {
    const formatted =
      value % 1 === 0 || Math.abs(value) >= 100
        ? value.toLocaleString('en-US', { maximumFractionDigits: 0 })
        : value.toFixed(1);
    return `${formatted} ${custom}`;
  }
  switch (metricType) {
    case 'DISTANCE_KM':
      return `${value.toFixed(1)} km`;
    case 'STEPS':
      return `${Math.round(value).toLocaleString('en-US')} steps`;
    case 'VOLUME_KG':
      return `${Math.round(value).toLocaleString('en-US')} kg`;
    case 'ACTIVE_MINUTES':
      return `${Math.round(value)} min`;
    case 'CALORIES_KCAL':
      return `${Math.round(value).toLocaleString('en-US')} kcal`;
    case 'WORKOUT_COUNT':
      return `${Math.round(value)} sessions`;
    case 'REPS':
      return `${Math.round(value).toLocaleString('en-US')} reps`;
    case 'DURATION_SECONDS':
      return `${Math.round(value).toLocaleString('en-US')} s`;
    case 'CUSTOM_POINTS':
      return `${value % 1 === 0 ? Math.round(value).toLocaleString('en-US') : value.toFixed(1)} pts`;
    default:
      return value.toFixed(1);
  }
}

function metricLabel(metricType: MetricType): string {
  switch (metricType) {
    case 'DISTANCE_KM':
      return 'Distance';
    case 'STEPS':
      return 'Steps';
    case 'VOLUME_KG':
      return 'Volume';
    case 'ACTIVE_MINUTES':
      return 'Active min';
    case 'CALORIES_KCAL':
      return 'Calories';
    case 'WORKOUT_COUNT':
      return 'Workouts';
    case 'REPS':
      return 'Reps';
    case 'DURATION_SECONDS':
      return 'Duration';
    case 'CUSTOM_POINTS':
      return 'Points';
    default:
      return metricType;
  }
}

function scoreLogForCompetition(
  log: AnalyticsLogInput,
  competition: AnalyticsCompetitionInput,
  rules: CompetitionRulesConfig | null,
  dateKey: string,
): number | null {
  if (competition.winCondition === 'MULTI_METRIC_POINTS' && rules?.metricWeights?.length) {
    let matchedWeight = null;
    for (const w of rules.metricWeights) {
      if (w.metricType === log.metricType && matchesExerciseFilter(log.metadata, w.exerciseFilter)) {
        matchedWeight = w;
        break;
      }
    }
    if (!matchedWeight) return null;
    const base = log.value * matchedWeight.pointsPerUnit;
    const mult = rules.weekendMultiplier && isWeekendDateKey(dateKey) ? rules.weekendMultiplier : 1;
    return base * mult;
  }

  if (log.metricType !== competition.metricType) return null;
  if (!matchesExerciseFilter(log.metadata, rules?.exerciseFilter)) return null;
  return log.value;
}

export function computeCompetitionAnalytics(params: {
  competition: AnalyticsCompetitionInput;
  participants: AnalyticsParticipantInput[];
  logs: AnalyticsLogInput[];
  viewerUserId: string;
  currentPeriod?: CurrentPeriodInfo | null;
  now?: Date;
  /** Each participant's own dates; empty for a challenge on a shared clock. */
  calendars?: Map<string, Calendar>;
}): CompetitionAnalytics {
  const { competition, participants, logs, viewerUserId, currentPeriod } = params;
  const now = params.now ?? new Date();
  const rules = parseRulesConfig(competition.rulesConfig);
  const calendars = params.calendars ?? new Map<string, Calendar>();
  // The dates on show are the viewer's own, where there are personal ones.
  const own = calendars.get(viewerUserId) ?? [...calendars.values()][0];
  const tz = own?.zone ?? (rules?.timezone || 'UTC');

  const mode: CompetitionAnalyticsMode =
    participants.length === 2 ? 'HEAD_TO_HEAD' : participants.length >= 3 ? 'GROUP' : 'SOLO';

  const startMs = competition.startTime.getTime();
  const endMs = Math.max(startMs + 60_000, competition.endTime.getTime());
  const totalDurationMs = Math.max(60_000, endMs - startMs);
  const effectiveNowMs = Math.min(Math.max(now.getTime(), startMs), endMs);
  const elapsedMs =
    competition.status === 'COMPLETED'
      ? totalDurationMs
      : competition.status === 'UPCOMING'
        ? 0
        : effectiveNowMs - startMs;

  const elapsedPct = round2(Math.max(0, Math.min(100, (elapsedMs / totalDurationMs) * 100)));
  const startDateKey = own?.startDate ?? getLocalDateKey(competition.startTime, tz);
  const endDateKey = own?.endDate ?? lastDateKey(competition.startTime, competition.endTime, tz);
  const todayKey = own?.today ?? getLocalDateKey(new Date(effectiveNowMs), tz);

  const startDayMs = dateKeyToUtcMs(startDateKey);
  const endDayMs = dateKeyToUtcMs(endDateKey);
  const todayDayMs = dateKeyToUtcMs(todayKey);

  const totalDays = Math.max(1, Math.floor((endDayMs - startDayMs) / MS_PER_DAY) + 1);
  const elapsedDays =
    competition.status === 'UPCOMING'
      ? 0
      : competition.status === 'COMPLETED'
        ? totalDays
        : Math.max(1, Math.min(totalDays, Math.floor((todayDayMs - startDayMs) / MS_PER_DAY) + 1));
  const daysRemaining = Math.max(0, totalDays - elapsedDays);

  const dayLabel =
    competition.status === 'COMPLETED'
      ? 'COMPLETED'
      : competition.status === 'UPCOMING'
        ? 'UPCOMING'
        : `DAY ${elapsedDays} OF ${totalDays}`;

  // Build ordered list of competition date keys up to effective today
  const allElapsedDateKeys: string[] = [];
  const capDayMs =
    competition.status === 'COMPLETED'
      ? endDayMs
      : Math.min(endDayMs, Math.max(startDayMs, todayDayMs));
  if (competition.status !== 'UPCOMING') {
    for (let cursor = startDayMs; cursor <= capDayMs && allElapsedDateKeys.length < 400; cursor += MS_PER_DAY) {
      allElapsedDateKeys.push(utcMsToDateKey(cursor));
    }
  }
  if (allElapsedDateKeys.length === 0) {
    allElapsedDateKeys.push(startDateKey);
  }

  // Bucket scored logs per user per dateKey
  const participantById = new Map(participants.map((p) => [p.userId, p]));
  const dailyTotalsByUser = new Map<string, Map<string, number>>();
  for (const p of participants) {
    dailyTotalsByUser.set(p.userId, new Map<string, number>());
  }

  const relevantFeedLogs: Array<{ log: AnalyticsLogInput; score: number }> = [];
  const multiMetricTotalsByUser = new Map<string, Map<string, number>>();

  for (const log of logs) {
    if (!participantById.has(log.userId)) continue;
    const calendar = calendars.get(log.userId);
    const dateKey = calendar ? logDate(log, calendar.zone) : getLocalDateKey(log.recordedAt, tz);
    if (calendar && (dateKey < calendar.startDate || dateKey > calendar.endDate)) continue;
    const score = scoreLogForCompetition(log, competition, rules, dateKey);
    if (score == null) continue;

    const userDaily = dailyTotalsByUser.get(log.userId)!;
    userDaily.set(dateKey, (userDaily.get(dateKey) ?? 0) + score);
    relevantFeedLogs.push({ log, score });

    if (competition.winCondition === 'MULTI_METRIC_POINTS' && rules?.metricWeights?.length) {
      const mw = rules.metricWeights.find(
        (w) => w.metricType === log.metricType && matchesExerciseFilter(log.metadata, w.exerciseFilter),
      );
      if (mw) {
        const key = `${mw.metricType}:${mw.exerciseFilter ?? ''}`;
        if (!multiMetricTotalsByUser.has(log.userId)) {
          multiMetricTotalsByUser.set(log.userId, new Map<string, number>());
        }
        const mMap = multiMetricTotalsByUser.get(log.userId)!;
        mMap.set(key, (mMap.get(key) ?? 0) + score);
      }
    }
  }

  // Compute leader reference
  const leaderValue = participants.reduce((max, p) => Math.max(max, p.currentValue), 0);
  const safeLeader = Math.max(leaderValue, 1);
  const targetVal = competition.targetValue && competition.targetValue > 0 ? competition.targetValue : null;
  const elapsedFraction = Math.max(0.01, elapsedPct / 100);

  // Per-participant derived analytics
  const participantAnalytics: ParticipantAnalytics[] = participants.map((p) => {
    const userDaily = dailyTotalsByUser.get(p.userId) ?? new Map<string, number>();
    const todayValue = round2(userDaily.get(calendars.get(p.userId)?.today ?? todayKey) ?? 0);
    let peakDay = 0;
    let activeDays = 0;
    for (const v of userDaily.values()) {
      if (v > 0) {
        activeDays++;
        if (v > peakDay) peakDay = v;
      }
    }
    const dayDivisor = Math.max(1, elapsedDays);
    const dailyAvg = round2(p.currentValue / dayDivisor);
    const goalPct = targetVal
      ? round2(Math.max(0, Math.min(100, (p.currentValue / targetVal) * 100)))
      : round2(Math.max(0, Math.min(100, (p.currentValue / safeLeader) * 100)));
    const shareOfLeaderPct =
      leaderValue > 0
        ? round2(Math.max(0, Math.min(100, (p.currentValue / leaderValue) * 100)))
        : 0;
    const gapToLeader = round2(Math.max(0, leaderValue - p.currentValue));
    const paceProjectedTotal =
      competition.status === 'UPCOMING'
        ? 0
        : competition.status === 'COMPLETED'
          ? round2(p.currentValue)
          : round2(p.currentValue / elapsedFraction);
    const onTrackForGoal = targetVal
      ? competition.status === 'UPCOMING'
        ? null
        : paceProjectedTotal >= targetVal
      : null;

    return {
      userId: p.userId,
      todayValue,
      dailyAvg,
      peakDay: round2(peakDay),
      activeDays,
      goalPct,
      shareOfLeaderPct,
      gapToLeader,
      paceProjectedTotal,
      onTrackForGoal,
    };
  });

  const analyticsById = new Map(participantAnalytics.map((a) => [a.userId, a]));

  // Select tracked contenders for dailySeries (both in H2H; up to top 4 including viewer in GROUP)
  const trackedIds = new Set<string>();
  if (mode === 'HEAD_TO_HEAD') {
    for (const p of participants) trackedIds.add(p.userId);
  } else {
    for (const p of participants.slice(0, 4)) trackedIds.add(p.userId);
    if (participantById.has(viewerUserId) && !trackedIds.has(viewerUserId)) {
      if (trackedIds.size >= 4) {
        const last = [...trackedIds].pop();
        if (last) trackedIds.delete(last);
      }
      trackedIds.add(viewerUserId);
    }
  }

  // Build cumulative totals prior to the 7-day window so cumulative curves remain accurate
  const windowKeys = allElapsedDateKeys.slice(-7);
  const windowStartKey = windowKeys[0]!;
  const runningCumulative = new Map<string, number>();
  for (const uid of trackedIds) {
    let prior = 0;
    const userDaily = dailyTotalsByUser.get(uid);
    if (userDaily) {
      for (const dk of allElapsedDateKeys) {
        if (dk >= windowStartKey) break;
        prior += userDaily.get(dk) ?? 0;
      }
    }
    runningCumulative.set(uid, prior);
  }

  const dailyTarget =
    currentPeriod?.effectiveTarget && currentPeriod.effectiveTarget > 0
      ? round2(currentPeriod.effectiveTarget)
      : targetVal
        ? round2(targetVal / totalDays)
        : null;

  const dailySeries: DailySeriesPoint[] = windowKeys.map((dateKey) => {
    const dayNumber = Math.max(1, Math.floor((dateKeyToUtcMs(dateKey) - startDayMs) / MS_PER_DAY) + 1);
    const values: Record<string, number> = {};
    const cumulative: Record<string, number> = {};

    for (const uid of trackedIds) {
      const val = round2(dailyTotalsByUser.get(uid)?.get(dateKey) ?? 0);
      const nextCum = round2((runningCumulative.get(uid) ?? 0) + val);
      runningCumulative.set(uid, nextCum);
      values[uid] = val;
      cumulative[uid] = nextCum;
    }

    return {
      dateKey,
      label: shortWeekdayLabel(dateKey),
      dayNumber,
      dailyTarget,
      values,
      cumulative,
    };
  });

  // Build Head-to-Head matchup telemetry ONLY for exact 2-player competitions
  let headToHead: HeadToHeadAnalytics | null = null;
  if (mode === 'HEAD_TO_HEAD') {
    const viewerInMatch = participants.find((p) => p.userId === viewerUserId);
    const leftParticipant = viewerInMatch ?? participants[0]!;
    const rightParticipant = participants.find((p) => p.userId !== leftParticipant.userId)!;

    const leftStats = analyticsById.get(leftParticipant.userId)!;
    const rightStats = analyticsById.get(rightParticipant.userId)!;

    // Daily head-to-head series record (W-L-T across days where at least one logged > 0)
    const leftDaily = dailyTotalsByUser.get(leftParticipant.userId) ?? new Map<string, number>();
    const rightDaily = dailyTotalsByUser.get(rightParticipant.userId) ?? new Map<string, number>();
    let leftWins = 0;
    let rightWins = 0;
    let ties = 0;

    for (const dk of allElapsedDateKeys) {
      const l = leftDaily.get(dk) ?? 0;
      const r = rightDaily.get(dk) ?? 0;
      if (l <= 0 && r <= 0) continue;
      if (Math.abs(l - r) < 1e-6) {
        ties++;
      } else if (l > r) {
        leftWins++;
      } else {
        rightWins++;
      }
    }

    // Deterministic win outlook summing strictly to 100
    let leftPct = 50;
    let rightPct = 50;
    if (competition.status === 'COMPLETED') {
      if (leftParticipant.rank < rightParticipant.rank) {
        leftPct = 100;
        rightPct = 0;
      } else if (rightParticipant.rank < leftParticipant.rank) {
        leftPct = 0;
        rightPct = 100;
      }
    } else if (leftParticipant.currentValue > 0 || rightParticipant.currentValue > 0) {
      const denom = Math.max(targetVal ?? Math.max(leftParticipant.currentValue + rightParticipant.currentValue, 1), 1);
      const delta = (leftParticipant.currentValue - rightParticipant.currentValue) / denom;
      const weight = 1.6 + 3.2 * (elapsedPct / 100);
      const raw = 1 / (1 + Math.exp(-delta * weight));
      leftPct = Math.max(5, Math.min(95, Math.round(raw * 100)));
      rightPct = 100 - leftPct;
    }

    const diff = round2(Math.abs(leftParticipant.currentValue - rightParticipant.currentValue));
    const leftIsViewer = leftParticipant.userId === viewerUserId;
    const leftName = leftIsViewer ? 'You' : leftParticipant.username;
    const rightName = rightParticipant.username;

    const daysAhead = leftParticipant.completedPeriods - rightParticipant.completedPeriods;
    const byDays = competition.winCondition === 'DAILY_QUOTA_STREAK' && (daysAhead !== 0 || leftParticipant.completedPeriods > 0);
    const leadSummary = byDays
      ? daysAhead === 0
        ? 'Tied on days cleared'
        : `${daysAhead > 0 ? (leftIsViewer ? "You're ahead" : `${leftName} leads`) : `${rightName} leads`} by ${Math.abs(daysAhead)} day${Math.abs(daysAhead) === 1 ? '' : 's'}`
      : diff < 0.01
        ? 'Tied — log to break the deadlock'
        : leftParticipant.currentValue > rightParticipant.currentValue
          ? `${leftIsViewer ? "You're ahead" : `${leftName} leads`} by ${formatCompactValue(diff, competition.metricType, competition.unitLabel)}`
          : `${rightName} leads by ${formatCompactValue(diff, competition.metricType, competition.unitLabel)}`;

    let breakdownRows: BreakdownRow[];
    if (competition.winCondition === 'MULTI_METRIC_POINTS' && rules?.metricWeights?.length) {
      const leftMulti = multiMetricTotalsByUser.get(leftParticipant.userId) ?? new Map<string, number>();
      const rightMulti = multiMetricTotalsByUser.get(rightParticipant.userId) ?? new Map<string, number>();
      breakdownRows = rules.metricWeights.slice(0, 5).map((mw, idx) => {
        const key = `${mw.metricType}:${mw.exerciseFilter ?? ''}`;
        const lv = round2(leftMulti.get(key) ?? 0);
        const rv = round2(rightMulti.get(key) ?? 0);
        return {
          key: `metric-${idx}-${mw.metricType}`,
          label: mw.label?.trim() || mw.exerciseFilter?.trim() || metricLabel(mw.metricType),
          category: 'METRIC',
          leftValue: lv,
          rightValue: rv,
          maxValue: Math.max(lv, rv, 1),
          capValue: null,
          metricType: 'CUSTOM_POINTS',
          unitLabel: 'pts',
        };
      });
    } else {
      const hasCadence = Boolean(currentPeriod && currentPeriod.totalPeriods > 0);
      const todayCap =
        currentPeriod?.effectiveTarget && currentPeriod.effectiveTarget > 0
          ? round2(currentPeriod.effectiveTarget)
          : targetVal
            ? round2(targetVal / totalDays)
            : null;
      const consistencyLeft = hasCadence ? leftParticipant.completedPeriods : leftWins;
      const consistencyRight = hasCadence ? rightParticipant.completedPeriods : rightWins;
      const consistencyCap = hasCadence ? currentPeriod!.totalPeriods : Math.max(leftWins + rightWins + ties, elapsedDays);

      breakdownRows = [
        {
          key: 'today',
          label: 'Today',
          category: 'TODAY',
          leftValue: leftStats.todayValue,
          rightValue: rightStats.todayValue,
          maxValue: Math.max(todayCap ?? 0, leftStats.todayValue, rightStats.todayValue, 1),
          capValue: todayCap,
          metricType: competition.metricType,
          unitLabel: competition.unitLabel,
        },
        {
          key: 'total',
          label: 'Total',
          category: 'TOTAL',
          leftValue: round2(leftParticipant.currentValue),
          rightValue: round2(rightParticipant.currentValue),
          maxValue: Math.max(targetVal ?? 0, leftParticipant.currentValue, rightParticipant.currentValue, 1),
          capValue: targetVal ? round2(targetVal) : null,
          metricType: competition.metricType,
          unitLabel: competition.unitLabel,
        },
        {
          key: 'consistency',
          label: hasCadence ? 'Periods cleared' : 'Days won',
          category: 'CONSISTENCY',
          leftValue: consistencyLeft,
          rightValue: consistencyRight,
          maxValue: Math.max(consistencyCap, consistencyLeft, consistencyRight, 1),
          capValue: consistencyCap,
          metricType: 'WORKOUT_COUNT',
          unitLabel: hasCadence ? 'cleared' : 'days',
        },
        {
          key: 'peak',
          label: 'Best day',
          category: 'PEAK',
          leftValue: leftStats.peakDay,
          rightValue: rightStats.peakDay,
          maxValue: Math.max(leftStats.peakDay, rightStats.peakDay, 1),
          capValue: null,
          metricType: competition.metricType,
          unitLabel: competition.unitLabel,
        },
      ];
    }

    headToHead = {
      leftUserId: leftParticipant.userId,
      rightUserId: rightParticipant.userId,
      leftTodayValue: leftStats.todayValue,
      rightTodayValue: rightStats.todayValue,
      leftGoalPct: leftStats.goalPct,
      rightGoalPct: rightStats.goalPct,
      seriesRecord: { leftWins, rightWins, ties },
      winOutlook: {
        leftPct,
        rightPct,
        label:
          competition.status === 'COMPLETED'
            ? 'Final result'
            : 'Projected win chance',
      },
      leadSummary,
      breakdownRows,
    };
  }

  // Recent feed (last 8 scored logs)
  const recentFeed: CompetitionFeedItem[] = relevantFeedLogs
    .sort((a, b) => b.log.recordedAt.getTime() - a.log.recordedAt.getTime())
    .slice(0, 8)
    .map(({ log, score }) => {
      const p = participantById.get(log.userId)!;
      return {
        id: log.id,
        userId: p.userId,
        displayName: p.displayName,
        username: p.username,
        avatarUrl: p.avatarUrl,
        metricType: competition.winCondition === 'MULTI_METRIC_POINTS' ? 'CUSTOM_POINTS' : log.metricType,
        value: round2(score),
        exerciseName: extractExerciseName(log.metadata),
        source: log.source,
        recordedAt: log.recordedAt.toISOString(),
      };
    });

  return {
    mode,
    viewerUserId,
    timeProgress: {
      elapsedPct,
      elapsedDays,
      totalDays,
      daysRemaining,
      dayLabel,
    },
    participants: participantAnalytics,
    dailySeries,
    headToHead,
    recentFeed,
  };
}
