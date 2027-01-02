import type { MetricType } from '@prisma/client';

const UNITS: Record<MetricType, string> = {
  DISTANCE_KM: 'km',
  STEPS: 'steps',
  VOLUME_KG: 'kg',
  ACTIVE_MINUTES: 'min',
  CALORIES_KCAL: 'kcal',
  WORKOUT_COUNT: 'workouts',
  REPS: 'reps',
  DURATION_SECONDS: 'sec',
  CUSTOM_POINTS: 'points',
};

/** An amount as a notification words it. Stored units are metric. */
export const formatAmount = (value: number, metric: MetricType, unitLabel: string | null): string =>
  `${Math.round(value * 100) / 100} ${unitLabel?.trim() || UNITS[metric]}`;
