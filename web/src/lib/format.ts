export function formatMetricValue(value: number, metricType: string): string {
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
      return `${Math.round(value)} workouts`;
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
    default:
      return condition;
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
