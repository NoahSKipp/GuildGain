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

export function sportAccent(sport: string): string {
  switch (sport) {
    case 'RUNNING':
      return 'var(--primary)';
    case 'WALKING':
      return 'var(--teal)';
    case 'STRENGTH':
      return 'var(--sage)';
    case 'CYCLING':
      return 'var(--coral)';
    case 'SWIMMING':
      return 'var(--teal)';
    default:
      return 'var(--amber)';
  }
}

export function sportPillClass(sport: string): string {
  switch (sport) {
    case 'RUNNING':
      return 'pill-primary';
    case 'WALKING':
    case 'SWIMMING':
      return 'pill-teal';
    case 'STRENGTH':
      return 'pill-sage';
    case 'CYCLING':
      return 'pill-coral';
    default:
      return 'pill-xp';
  }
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

export function formatTodayDate(): string {
  return new Date().toLocaleDateString('en-US', {
    weekday: 'long',
    month: 'short',
    day: 'numeric',
  });
}

export function getLastSevenDayLabels(): string[] {
  const letters = ['S', 'M', 'T', 'W', 'T', 'F', 'S'];
  const labels: string[] = [];
  const today = new Date();
  for (let i = 6; i >= 0; i--) {
    const d = new Date(today);
    d.setDate(today.getDate() - i);
    labels.push(letters[d.getDay()] ?? '·');
  }
  return labels;
}

export function resolveAvatarUrl(raw: string | null | undefined): string | null {
  if (!raw) return null;
  if (raw.startsWith('http://') || raw.startsWith('https://')) return raw;
  return raw.startsWith('/') ? raw : `/${raw}`;
}
