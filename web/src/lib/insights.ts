import type {
  ActivityLogItem,
  CompetitionDetail,
  CompetitionSummary,
  GuildLeaderboardEntry,
  UnitSystem,
  WeekStartDay,
} from './api';
import { formatDistanceValue, formatMetricValue } from './format';

export type HealthCadenceMetric = 'STEPS' | 'DISTANCE_KM' | 'ACTIVE_MINUTES' | 'VOLUME_KG';

export interface DailyMetricBucket {
  isoDate: string;
  dayLabel: string;
  isToday: boolean;
  isFuture?: boolean;
  steps: number;
  distanceKm: number;
  activeMinutes: number;
  volumeKg: number;
  caloriesKcal: number;
  hasActivity: boolean;
}

export interface DailyHealthSummary {
  stepsToday: number;
  steps7dAvg: number;
  stepsDeltaPct: number | null;
  distanceKmToday: number;
  distanceKm7dTotal: number;
  activeMinutesToday: number;
  activeMinutes7dAvg: number;
  volumeKgToday: number;
  volumeKg7dTotal: number;
  caloriesToday: number;
  activeDaysLast7: number;
  activeDaysThisWeek: number;
  weekStartsOn: WeekStartDay;
  healthConnectLogsToday: number;
  lastHealthSyncIso: string | null;
  daysLast7: DailyMetricBucket[];
  weekDays: DailyMetricBucket[];
}

export interface CompetitionStandingInsight {
  headline: string;
  gapLabel: string;
  secondaryMetricTitle: string | null;
  secondaryMetricValue: string | null;
  projectedXp: number;
  inPayoutZone: boolean;
  payoutLabel: string;
}

export interface GuildStandingSummary {
  myRank: number | null;
  totalMembers: number;
  gapLabel: string;
}

function localDateKey(d: Date): string {
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
}

export function getBucketValue(bucket: DailyMetricBucket, metric: HealthCadenceMetric): number {
  switch (metric) {
    case 'STEPS':
      return bucket.steps;
    case 'DISTANCE_KM':
      return bucket.distanceKm;
    case 'ACTIVE_MINUTES':
      return bucket.activeMinutes;
    case 'VOLUME_KG':
      return bucket.volumeKg;
  }
}

export function computeDailyHealthSummary(
  activities: ActivityLogItem[],
  now: Date = new Date(),
  weekStartsOn: WeekStartDay = 'MONDAY',
): DailyHealthSummary {
  const dayLetters = ['S', 'M', 'T', 'W', 'T', 'F', 'S'];
  const todayStart = new Date(now.getFullYear(), now.getMonth(), now.getDate());
  const todayKey = localDateKey(todayStart);

  // Rolling 7 days ending today (for averages/deltas)
  const buckets: DailyMetricBucket[] = [];
  const indexByKey = new Map<string, number>();

  for (let i = 6; i >= 0; i--) {
    const d = new Date(todayStart.getFullYear(), todayStart.getMonth(), todayStart.getDate() - i);
    const key = localDateKey(d);
    indexByKey.set(key, buckets.length);
    buckets.push({
      isoDate: key,
      dayLabel: dayLetters[d.getDay()] ?? '·',
      isToday: i === 0,
      isFuture: false,
      steps: 0,
      distanceKm: 0,
      activeMinutes: 0,
      volumeKg: 0,
      caloriesKcal: 0,
      hasActivity: false,
    });
  }

  // Calendar week containing today aligned to user's weekStartsOn
  const offsetFromStart =
    weekStartsOn === 'SUNDAY' ? todayStart.getDay() : (todayStart.getDay() + 6) % 7;
  const weekStart = new Date(
    todayStart.getFullYear(),
    todayStart.getMonth(),
    todayStart.getDate() - offsetFromStart,
  );
  const weekDays: DailyMetricBucket[] = [];
  const weekIndexByKey = new Map<string, number>();
  for (let i = 0; i < 7; i++) {
    const d = new Date(weekStart.getFullYear(), weekStart.getMonth(), weekStart.getDate() + i);
    const key = localDateKey(d);
    weekIndexByKey.set(key, i);
    weekDays.push({
      isoDate: key,
      dayLabel: dayLetters[d.getDay()] ?? '·',
      isToday: key === todayKey,
      isFuture: d.getTime() > todayStart.getTime(),
      steps: 0,
      distanceKm: 0,
      activeMinutes: 0,
      volumeKg: 0,
      caloriesKcal: 0,
      hasActivity: false,
    });
  }

  let healthConnectLogsToday = 0;
  let lastHealthSyncIso: string | null = null;
  let latestHealthSyncMs = -Infinity;

  const accumulate = (target: DailyMetricBucket, a: ActivityLogItem) => {
    if (a.value > 0) {
      target.hasActivity = true;
    }
    switch (a.metricType) {
      case 'STEPS':
        target.steps += a.value;
        break;
      case 'DISTANCE_KM':
        target.distanceKm += a.value;
        break;
      case 'ACTIVE_MINUTES':
        target.activeMinutes += a.value;
        break;
      case 'VOLUME_KG':
        target.volumeKg += a.value;
        break;
      case 'CALORIES_KCAL':
        target.caloriesKcal += a.value;
        break;
      default:
        break;
    }
  };

  for (const a of activities) {
    const parsed = new Date(a.recordedAt);
    if (Number.isNaN(parsed.getTime())) continue;

    if (a.source === 'HEALTH_CONNECT' && parsed.getTime() > latestHealthSyncMs) {
      latestHealthSyncMs = parsed.getTime();
      lastHealthSyncIso = a.recordedAt;
    }

    const key = localDateKey(parsed);
    if (a.source === 'HEALTH_CONNECT' && key === todayKey) {
      healthConnectLogsToday += 1;
    }

    const idx = indexByKey.get(key);
    if (idx !== undefined) {
      accumulate(buckets[idx]!, a);
    }

    const weekIdx = weekIndexByKey.get(key);
    if (weekIdx !== undefined) {
      accumulate(weekDays[weekIdx]!, a);
    }
  }

  const todayBucket = buckets[buckets.length - 1]!;
  const steps7dTotal = buckets.reduce((acc, b) => acc + b.steps, 0);
  const activeMin7dTotal = buckets.reduce((acc, b) => acc + b.activeMinutes, 0);
  const distanceKm7dTotal = Number(buckets.reduce((acc, b) => acc + b.distanceKm, 0).toFixed(1));
  const volumeKg7dTotal = Math.round(buckets.reduce((acc, b) => acc + b.volumeKg, 0));

  const steps7dAvg = Math.round(steps7dTotal / 7);
  const activeMinutes7dAvg = Math.round(activeMin7dTotal / 7);
  const stepsDeltaPct =
    steps7dAvg > 0 ? Math.round(((todayBucket.steps - steps7dAvg) / steps7dAvg) * 100) : null;
  const activeDaysLast7 = buckets.filter((b) => b.hasActivity).length;
  const activeDaysThisWeek = weekDays.filter((b) => b.hasActivity).length;

  return {
    stepsToday: Math.round(todayBucket.steps),
    steps7dAvg,
    stepsDeltaPct,
    distanceKmToday: Number(todayBucket.distanceKm.toFixed(1)),
    distanceKm7dTotal,
    activeMinutesToday: Math.round(todayBucket.activeMinutes),
    activeMinutes7dAvg,
    volumeKgToday: Math.round(todayBucket.volumeKg),
    volumeKg7dTotal,
    caloriesToday: Math.round(todayBucket.caloriesKcal),
    activeDaysLast7,
    activeDaysThisWeek,
    weekStartsOn,
    healthConnectLogsToday,
    lastHealthSyncIso,
    daysLast7: buckets,
    weekDays,
  };
}

function formatCompactDelta(delta: number, metricType: string): string {
  const abs = Math.abs(delta);
  return formatMetricValue(abs, metricType);
}

export function computeCompetitionStandingInsight(
  comp: CompetitionSummary,
  detail: CompetitionDetail | null,
  currentUserId?: string,
  now: Date = new Date(),
  unitSystem: UnitSystem = 'METRIC',
): CompetitionStandingInsight {
  const participants = detail?.participants ?? [];
  const sorted = [...participants].sort((a, b) => a.rank - b.rank);
  const me = currentUserId ? sorted.find((p) => p.userId === currentUserId) : undefined;
  const rank = me?.rank ?? comp.myRank;
  const myValue = me?.currentValue ?? comp.myCurrentValue;
  const first = sorted[0];
  const second = sorted[1];

  const participantCount = Math.max(comp.participantCount, sorted.length);
  const isTopHeavy = detail?.payoutBreakdown
    ? detail.payoutBreakdown.rule === 'TOP_HEAVY_75_25'
    : participantCount >= 4;
  const firstPlaceXp = detail?.payoutBreakdown
    ? detail.payoutBreakdown.firstPlaceXp
    : isTopHeavy
      ? Math.round(comp.calculatedXpPool * 0.75)
      : participantCount >= 2
        ? comp.calculatedXpPool
        : 0;
  const secondPlaceXp = detail?.payoutBreakdown
    ? detail.payoutBreakdown.secondPlaceXp
    : isTopHeavy
      ? comp.calculatedXpPool - firstPlaceXp
      : 0;

  const unitLabel = detail?.unitLabel ?? detail?.rulesConfig?.unitLabel ?? comp.unitLabel ?? null;
  const fmt = (value: number) =>
    formatMetricValue(Math.abs(value), comp.metricType, unitLabel, unitSystem);

  let gapLabel = 'Join to track';
  if (rank === 1) {
    if (second) {
      const lead = myValue - second.currentValue;
      gapLabel =
        lead > 0
          ? `Lead +${fmt(lead)}`
          : `Tied with ${second.displayName.split(' ')[0]}`;
    } else {
      gapLabel = 'Leading field';
    }
  } else if (rank && rank > 1) {
    const leaderVal = first?.currentValue ?? comp.leaderValue;
    const gap = Math.max(0, leaderVal - myValue);
    if (first && gap > 0) {
      const leaderShort = first.displayName.split(' ')[0];
      gapLabel = `${fmt(gap)} behind ${leaderShort}`;
    } else if (gap > 0) {
      gapLabel = `${fmt(gap)} behind #1`;
    } else {
      gapLabel = `Tied with #${rank - 1}`;
    }
  }

  const endMs = new Date(comp.endTime).getTime();
  const hoursLeft = Number.isNaN(endMs) ? 0 : Math.max(0, (endMs - now.getTime()) / 3_600_000);
  const totalMinutesLeft = Math.floor(hoursLeft * 60);
  const timeLeftShort =
    Number.isNaN(endMs)
      ? '—'
      : totalMinutesLeft <= 0
        ? 'Ended'
        : totalMinutesLeft >= 1440
          ? `${Math.floor(totalMinutesLeft / 1440)}d ${Math.floor((totalMinutesLeft % 1440) / 60)}h left`
          : totalMinutesLeft >= 60
            ? `${Math.floor(totalMinutesLeft / 60)}h ${totalMinutesLeft % 60}m left`
            : `${Math.max(1, totalMinutesLeft)}m left`;

  const currentPeriod = detail?.currentPeriod ?? null;
  const myAnalytics = currentUserId
    ? detail?.analytics?.participants.find((p) => p.userId === currentUserId)
    : undefined;

  const isEliminated = Boolean(me?.isEliminated ?? comp.myIsEliminated);
  const rulesConfig = detail?.rulesConfig ?? comp.rulesConfig;
  const dqThreshold =
    rulesConfig?.maxMissedDays ??
    (rulesConfig?.eliminateOnMiss || comp.winCondition === 'LAST_STANDING'
      ? (rulesConfig?.gracePeriods ?? 0) + 1
      : null);
  const myMissed = me?.missedPeriods ?? comp.myMissedPeriods ?? 0;

  let secondaryMetricTitle: string | null = null;
  let secondaryMetricValue: string | null = null;

  if (comp.status === 'ACTIVE') {
    if (isEliminated) {
      secondaryMetricTitle = 'Status';
      secondaryMetricValue =
        dqThreshold != null ? `Disqualified (${myMissed}/${dqThreshold} missed)` : 'Disqualified';
    } else if (comp.winCondition === 'DAILY_QUOTA_STREAK' || comp.winCondition === 'LAST_STANDING') {
      const graceSuffix =
        dqThreshold != null
          ? ` · ${Math.max(0, dqThreshold - 1 - myMissed)} left`
          : '';
      if (currentPeriod) {
        const effTarget = currentPeriod.effectiveTarget;
        secondaryMetricTitle = "Today's quota";
        secondaryMetricValue =
          currentPeriod.myValue >= effTarget && effTarget > 0
            ? `Cleared · ${fmt(effTarget)}${graceSuffix}`
            : `${fmt(currentPeriod.myValue)} / ${fmt(effTarget)}${graceSuffix}`;
      } else {
        const baseTarget = rulesConfig?.progression?.baseTarget;
        if (baseTarget != null && baseTarget > 0) {
          secondaryMetricTitle = "Today's quota";
          secondaryMetricValue = `${fmt(0)} / ${fmt(baseTarget)}${graceSuffix}`;
        }
      }
    } else if (comp.winCondition === 'FIRST_TO_GOAL' && comp.targetValue != null) {
      const remaining = comp.targetValue - myValue;
      secondaryMetricTitle = 'To finish';
      secondaryMetricValue = remaining <= 0 ? 'Goal reached' : `${fmt(remaining)} left`;
    } else if (comp.winCondition === 'GOAL_COMPLETION' && comp.targetValue != null) {
      const remaining = comp.targetValue - myValue;
      if (remaining <= 0) {
        secondaryMetricTitle = 'To finish';
        secondaryMetricValue = 'Goal reached';
      } else if (hoursLeft > 24) {
        const perDay = remaining / Math.max(1, hoursLeft / 24);
        secondaryMetricTitle = 'Daily target';
        secondaryMetricValue =
          comp.metricType === 'DISTANCE_KM' && !unitLabel
            ? `${formatDistanceValue(perDay, unitSystem)}/day`
            : `${fmt(perDay)}/day`;
      } else {
        secondaryMetricTitle = 'To finish';
        secondaryMetricValue = `${fmt(remaining)} left`;
      }
    } else if ((myAnalytics?.todayValue ?? 0) > 0) {
      secondaryMetricTitle = 'Logged today';
      secondaryMetricValue = fmt(myAnalytics!.todayValue);
    } else if (dqThreshold != null) {
      const modeLabel = rulesConfig?.missCountMode === 'CONSECUTIVE' ? 'in a row' : 'total';
      secondaryMetricTitle = 'Miss limit';
      secondaryMetricValue = `${myMissed}/${dqThreshold} missed (${modeLabel})`;
    }
  }

  let headline = 'Every session counts';
  if (isEliminated) {
    headline = 'Disqualified — missed day limit reached';
  } else if (comp.status !== 'ACTIVE') {
    headline = 'Final standing';
  } else if (
    (comp.winCondition === 'DAILY_QUOTA_STREAK' || comp.winCondition === 'LAST_STANDING') &&
    currentPeriod
  ) {
    const remainingToday = currentPeriod.effectiveTarget - currentPeriod.myValue;
    headline =
      remainingToday <= 0 && currentPeriod.effectiveTarget > 0
        ? `${currentPeriod.label} cleared — streak alive`
        : `${fmt(Math.max(0, remainingToday))} left for ${currentPeriod.label}`;
  } else if (comp.winCondition === 'DAILY_QUOTA_STREAK' || comp.winCondition === 'LAST_STANDING') {
    const baseTarget = rulesConfig?.progression?.baseTarget;
    headline =
      baseTarget != null && baseTarget > 0
        ? `${fmt(baseTarget)} on the board today`
        : 'Stay consistent to keep your streak';
  } else if (comp.winCondition === 'FIRST_TO_GOAL' && comp.targetValue != null) {
    const remaining = comp.targetValue - myValue;
    headline =
      remaining <= 0 ? 'You crossed the finish line' : `${fmt(remaining)} to cross the finish line`;
  } else if (rank === 1 && second) {
    const lead = myValue - second.currentValue;
    headline =
      lead > 0
        ? `Leading by +${fmt(lead)}`
        : `Tied for first with ${second.displayName.split(' ')[0]}`;
  } else if (rank === 1) {
    headline = 'Out in front — keep the rhythm';
  } else if (rank && rank > 1 && first) {
    const gap = Math.max(0, first.currentValue - myValue);
    headline =
      gap > 0
        ? `${fmt(gap)} behind ${first.displayName.split(' ')[0]}${timeLeftShort !== 'Ended' && timeLeftShort !== '—' ? ` with ${timeLeftShort}` : ''}`
        : `Level with ${first.displayName.split(' ')[0]}`;
  } else if (comp.targetValue != null && myValue >= comp.targetValue) {
    headline = 'Goal complete';
  } else if (comp.targetValue != null) {
    headline = `${fmt(Math.max(0, comp.targetValue - myValue))} left before ${timeLeftShort}`;
  }

  let projectedXp = 0;
  let inPayoutZone = false;
  let payoutLabel = 'No payout';

  if (isEliminated) {
    payoutLabel = 'Disqualified · 0 XP';
  } else if (participantCount < 2) {
    payoutLabel = '2+ players required';
  } else if (rank === 1 && firstPlaceXp > 0) {
    projectedXp = firstPlaceXp;
    inPayoutZone = true;
    payoutLabel = `+${firstPlaceXp} XP (1st · ${isTopHeavy ? '75%' : '100%'})`;
  } else if (rank === 2 && isTopHeavy && secondPlaceXp > 0) {
    projectedXp = secondPlaceXp;
    inPayoutZone = true;
    payoutLabel = `+${secondPlaceXp} XP (2nd · 25%)`;
  } else if (rank && rank > 0) {
    const targetEntry = isTopHeavy ? second : first;
    if (targetEntry) {
      const gapToPay = Math.max(0, targetEntry.currentValue - myValue);
      payoutLabel = `${fmt(gapToPay)} to #${targetEntry.rank}`;
    } else {
      payoutLabel = 'Outside payout';
    }
  }

  return {
    headline,
    gapLabel,
    secondaryMetricTitle,
    secondaryMetricValue,
    projectedXp,
    inPayoutZone,
    payoutLabel,
  };
}

export function computeGuildStandingSummary(
  entries: GuildLeaderboardEntry[],
  currentUserId: string | undefined,
  scope: 'monthly' | 'all_time' | 'streaks',
): GuildStandingSummary {
  const totalMembers = entries.length;
  if (totalMembers === 0) {
    return { myRank: null, totalMembers: 0, gapLabel: 'No scores recorded yet' };
  }

  const sorted = [...entries].sort((a, b) => a.rank - b.rank);
  const me = currentUserId ? sorted.find((e) => e.userId === currentUserId) : undefined;
  if (!me) {
    return { myRank: null, totalMembers, gapLabel: `${totalMembers} ranked members` };
  }

  const unit = (val: number) =>
    scope === 'streaks' ? `${val}d` : `${val.toLocaleString('en-US')} XP`;

  if (me.rank === 1) {
    const second = sorted[1];
    if (!second) {
      return { myRank: 1, totalMembers, gapLabel: 'Leading the guild' };
    }
    const lead = me.score - second.score;
    return {
      myRank: 1,
      totalMembers,
      gapLabel: lead > 0 ? `Leading by +${unit(lead)}` : `Tied with ${second.displayName}`,
    };
  }

  const first = sorted[0]!;
  const gap = Math.max(0, first.score - me.score);
  return {
    myRank: me.rank,
    totalMembers,
    gapLabel: gap > 0 ? `${unit(gap)} behind ${first.displayName}` : `Tied with ${first.displayName}`,
  };
}
