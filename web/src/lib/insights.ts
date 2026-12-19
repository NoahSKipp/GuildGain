import type {
  ActivityLogItem,
  CompetitionDetail,
  CompetitionSummary,
  GuildLeaderboardEntry,
} from './api';
import { formatMetricValue } from './format';

export type HealthCadenceMetric = 'STEPS' | 'DISTANCE_KM' | 'ACTIVE_MINUTES' | 'VOLUME_KG';

export interface DailyMetricBucket {
  isoDate: string;
  dayLabel: string;
  isToday: boolean;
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
  healthConnectLogsToday: number;
  lastHealthSyncIso: string | null;
  daysLast7: DailyMetricBucket[];
}

export interface CompetitionStandingInsight {
  gapLabel: string;
  paceLabel: string | null;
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
): DailyHealthSummary {
  const dayLetters = ['S', 'M', 'T', 'W', 'T', 'F', 'S'];
  const buckets: DailyMetricBucket[] = [];
  const indexByKey = new Map<string, number>();

  for (let i = 6; i >= 0; i--) {
    const d = new Date(now.getFullYear(), now.getMonth(), now.getDate() - i);
    const key = localDateKey(d);
    indexByKey.set(key, buckets.length);
    buckets.push({
      isoDate: key,
      dayLabel: dayLetters[d.getDay()] ?? '·',
      isToday: i === 0,
      steps: 0,
      distanceKm: 0,
      activeMinutes: 0,
      volumeKg: 0,
      caloriesKcal: 0,
      hasActivity: false,
    });
  }

  const todayKey = localDateKey(now);
  let healthConnectLogsToday = 0;
  let lastHealthSyncIso: string | null = null;
  let latestHealthSyncMs = -Infinity;

  for (const a of activities) {
    const parsed = new Date(a.recordedAt);
    if (Number.isNaN(parsed.getTime())) continue;

    if (a.source === 'HEALTH_CONNECT' && parsed.getTime() > latestHealthSyncMs) {
      latestHealthSyncMs = parsed.getTime();
      lastHealthSyncIso = a.recordedAt;
    }

    const key = localDateKey(parsed);
    const idx = indexByKey.get(key);
    if (idx === undefined) continue;

    const b = buckets[idx]!;
    if (a.source === 'HEALTH_CONNECT' && key === todayKey) {
      healthConnectLogsToday += 1;
    }

    if (a.value > 0) {
      b.hasActivity = true;
    }

    switch (a.metricType) {
      case 'STEPS':
        b.steps += a.value;
        break;
      case 'DISTANCE_KM':
        b.distanceKm += a.value;
        break;
      case 'ACTIVE_MINUTES':
        b.activeMinutes += a.value;
        break;
      case 'VOLUME_KG':
        b.volumeKg += a.value;
        break;
      case 'CALORIES_KCAL':
        b.caloriesKcal += a.value;
        break;
      default:
        break;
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
    healthConnectLogsToday,
    lastHealthSyncIso,
    daysLast7: buckets,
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

  let gapLabel = 'Join to track';
  if (rank === 1) {
    if (second) {
      const lead = myValue - second.currentValue;
      gapLabel =
        lead > 0
          ? `Lead +${formatCompactDelta(lead, comp.metricType)}`
          : `Tied with ${second.displayName.split(' ')[0]}`;
    } else {
      gapLabel = 'Leading field';
    }
  } else if (rank && rank > 1) {
    const leaderVal = first?.currentValue ?? comp.leaderValue;
    const gap = Math.max(0, leaderVal - myValue);
    if (first && gap > 0) {
      const leaderShort = first.displayName.split(' ')[0];
      gapLabel = `${formatCompactDelta(gap, comp.metricType)} behind ${leaderShort}`;
    } else if (gap > 0) {
      gapLabel = `${formatCompactDelta(gap, comp.metricType)} behind #1`;
    } else {
      gapLabel = `Tied with #${rank - 1}`;
    }
  }

  let paceLabel: string | null = null;
  if (comp.targetValue != null && comp.status === 'ACTIVE') {
    const remaining = comp.targetValue - myValue;
    if (remaining <= 0) {
      paceLabel = 'Goal reached';
    } else {
      const hoursLeft = Math.max(0, (new Date(comp.endTime).getTime() - now.getTime()) / 3_600_000);
      if (hoursLeft <= 0) {
        paceLabel = `${formatCompactDelta(remaining, comp.metricType)} left`;
      } else {
        const effectiveDays = Math.max(0.5, hoursLeft / 24);
        const perDay = remaining / effectiveDays;
        paceLabel =
          comp.metricType === 'DISTANCE_KM'
            ? `${perDay.toFixed(1)} km/day`
            : `${formatMetricValue(perDay, comp.metricType)}/day`;
      }
    }
  }

  let projectedXp = 0;
  let inPayoutZone = false;
  let payoutLabel = 'No payout';

  if (participantCount < 2) {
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
      payoutLabel = `${formatCompactDelta(gapToPay, comp.metricType)} to #${targetEntry.rank}`;
    } else {
      payoutLabel = 'Outside payout';
    }
  }

  return { gapLabel, paceLabel, projectedXp, inPayoutZone, payoutLabel };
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
