import { MetricType } from '@prisma/client';
import { z } from 'zod';
import { calculateStrengthVolumeKg } from '../services/xp-engine.js';
import { blankOrNullToNull, blankOrNullToUndefined, nullToUndefined } from './zod-helpers.js';

/** What a person types in, whether it is logged at once or sent to the guild first. */
export const manualActivitySchema = z.object({
  competitionId: blankOrNullToNull(z.string().uuid()),
  metricType: z.nativeEnum(MetricType),
  value: nullToUndefined(z.number().min(0).max(10_000_000).optional()),
  exerciseName: blankOrNullToUndefined(z.string().trim().min(1).max(80)),
  sets: nullToUndefined(z.number().int().min(1).max(100).optional()),
  reps: nullToUndefined(z.number().int().min(1).max(500).optional()),
  weightKg: nullToUndefined(z.number().min(0).max(2000).optional()),
  recordedAt: blankOrNullToUndefined(z.string().datetime()),
  progressPhotoId: blankOrNullToUndefined(z.string().uuid()),
});

export type ManualEntry = z.infer<typeof manualActivitySchema>;

export const NO_VALUE = {
  error: 'Validation Error',
  message: 'Provide a positive value, sets/reps for REPS, or sets/reps/weightKg for VOLUME_KG',
};

/** The number the entry is worth in its metric. */
export function resolveValue(data: ManualEntry): number {
  const value = data.value ?? 0;
  if (
    data.metricType === 'VOLUME_KG' &&
    data.sets !== undefined &&
    data.reps !== undefined &&
    data.weightKg !== undefined
  ) {
    return calculateStrengthVolumeKg(data.sets, data.reps, data.weightKg);
  }
  if (data.metricType === 'REPS' && value <= 0 && data.reps !== undefined) {
    return (data.sets ?? 1) * data.reps;
  }
  return value;
}

export const entryMetadata = (data: ManualEntry) => ({
  ...(data.exerciseName ? { exerciseName: data.exerciseName } : {}),
  ...(data.sets !== undefined ? { sets: data.sets } : {}),
  ...(data.reps !== undefined ? { reps: data.reps } : {}),
  ...(data.weightKg !== undefined ? { weightKg: data.weightKg } : {}),
  ...(data.progressPhotoId ? { progressPhotoId: data.progressPhotoId } : {}),
});
