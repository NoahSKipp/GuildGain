import type { UnitSystem, WeekStartDay } from './api';

const KM_TO_MI = 0.621371;
const KG_TO_LB = 2.20462;

export function formatDistanceValue(km: number, unitSystem: UnitSystem = 'METRIC'): string {
  if (unitSystem === 'IMPERIAL') {
    return `${(km * KM_TO_MI).toFixed(1)} mi`;
  }
  return `${km.toFixed(1)} km`;
}

export function formatWeightValue(kg: number, unitSystem: UnitSystem = 'METRIC'): string {
  if (unitSystem === 'IMPERIAL') {
    return `${Math.round(kg * KG_TO_LB).toLocaleString('en-US')} lb`;
  }
  return `${Math.round(kg).toLocaleString('en-US')} kg`;
}

export function getOrderedWeekdays(
  weekStartsOn: WeekStartDay = 'MONDAY',
): Array<{ day: number; short: string; label: string }> {
  const mondayFirst = [
    { day: 1, short: 'M', label: 'Mon' },
    { day: 2, short: 'T', label: 'Tue' },
    { day: 3, short: 'W', label: 'Wed' },
    { day: 4, short: 'T', label: 'Thu' },
    { day: 5, short: 'F', label: 'Fri' },
    { day: 6, short: 'S', label: 'Sat' },
    { day: 7, short: 'S', label: 'Sun' },
  ];
  if (weekStartsOn === 'SUNDAY') {
    return [mondayFirst[6]!, ...mondayFirst.slice(0, 6)];
  }
  return mondayFirst;
}

export function formatMetricValue(
  value: number,
  metricType: string,
  unitLabel?: string | null,
  unitSystem: UnitSystem = 'METRIC',
): string {
  const custom = unitLabel?.trim();
  if (custom) {
    const formatted =
      Number.isInteger(value) || Math.abs(value) >= 100
        ? Math.round(value).toLocaleString('en-US')
        : value.toFixed(1);
    return `${formatted} ${custom}`;
  }
  switch (metricType) {
    case 'DISTANCE_KM':
      return formatDistanceValue(value, unitSystem);
    case 'STEPS':
      return `${Math.round(value).toLocaleString('en-US')} steps`;
    case 'VOLUME_KG':
      return formatWeightValue(value, unitSystem);
    case 'ACTIVE_MINUTES':
      return `${Math.round(value)} min`;
    case 'CALORIES_KCAL':
      return `${Math.round(value).toLocaleString('en-US')} kcal`;
    case 'WORKOUT_COUNT':
      return `${Math.round(value)} workouts`;
    case 'REPS':
      return `${Math.round(value).toLocaleString('en-US')} reps`;
    case 'DURATION_SECONDS':
      return `${Math.round(value).toLocaleString('en-US')} s`;
    case 'CUSTOM_POINTS':
      return `${Number.isInteger(value) ? value : value.toFixed(1)} pts`;
    default:
      return `${value.toFixed(1)}`;
  }
}

export function formatSportLabel(sport: string): string {
  return sport
    .toLowerCase()
    .split('_')
    .map((w) => w.charAt(0).toUpperCase() + w.slice(1))
    .join(' ');
}

export function formatWinCondition(condition: string): string {
  switch (condition) {
    case 'FIRST_TO_GOAL':
      return 'First to Goal';
    case 'MOST_IN_TIMEFRAME':
      return 'Most in Timeframe';
    case 'GOAL_COMPLETION':
      return 'Goal Completion';
    case 'DAILY_QUOTA_STREAK':
      return 'Daily Quota Streak';
    case 'LAST_STANDING':
      return 'Last Standing';
    case 'MULTI_METRIC_POINTS':
      return 'Multi-Metric Points';
    default:
      return condition;
  }
}

export function formatMetricLabel(metric: string): string {
  switch (metric) {
    case 'DISTANCE_KM':
      return 'Distance (km)';
    case 'STEPS':
      return 'Steps';
    case 'VOLUME_KG':
      return 'Strength volume (kg)';
    case 'ACTIVE_MINUTES':
      return 'Active minutes';
    case 'CALORIES_KCAL':
      return 'Calories (kcal)';
    case 'WORKOUT_COUNT':
      return 'Workout count';
    case 'REPS':
      return 'Reps';
    case 'DURATION_SECONDS':
      return 'Duration (sec)';
    case 'CUSTOM_POINTS':
      return 'Custom points';
    default:
      return metric;
  }
}

export function sportAccent(_sport?: string): string {
  return 'var(--accent-teal-arc)';
}

export function sportPillClass(_sport?: string): string {
  return 'gg-chip';
}

export function formatRelativeTime(iso: string): string {
  const diffSec = Math.floor((Date.now() - new Date(iso).getTime()) / 1000);
  if (diffSec < 60) return 'just now';
  const mins = Math.floor(diffSec / 60);
  if (mins < 60) return `${mins}m ago`;
  const hrs = Math.floor(mins / 60);
  if (hrs < 24) return `${hrs}h ago`;
  const days = Math.floor(hrs / 24);
  if (days < 30) return `${days}d ago`;
  return new Date(iso).toLocaleDateString();
}

export function formatTimeRemaining(endIso: string): string {
  const diffMs = new Date(endIso).getTime() - Date.now();
  if (Number.isNaN(diffMs) || diffMs <= 0) return 'Ended';
  const totalMinutes = Math.floor(diffMs / 60_000);
  const days = Math.floor(totalMinutes / 1440);
  const hours = Math.floor((totalMinutes % 1440) / 60);
  const minutes = totalMinutes % 60;
  if (days > 0) return `${days}d ${hours}h left`;
  if (hours > 0) return `${hours}h ${minutes}m left`;
  return `${Math.max(1, minutes)}m left`;
}

export function formatTodayDate(): string {
  return new Date().toLocaleDateString('en-US', {
    weekday: 'long',
    month: 'short',
    day: 'numeric',
  });
}

export function resolveAvatarUrl(raw: string | null | undefined): string | null {
  if (!raw) return null;
  if (raw.startsWith('http://') || raw.startsWith('https://')) return raw;
  return raw.startsWith('/') ? raw : `/${raw}`;
}
