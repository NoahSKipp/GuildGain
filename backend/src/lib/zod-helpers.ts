import { z } from 'zod';

/**
 * Coerces JSON `null` to `undefined` so optional and defaulted Zod fields
 * accept explicit nulls emitted by mobile clients without failing validation.
 */
export function nullToUndefined<T extends z.ZodTypeAny>(schema: T) {
  return z.preprocess((value) => (value === null ? undefined : value), schema);
}

/**
 * Normalizes `null`, empty strings, and whitespace-only strings to `null`,
 * while preserving `undefined` when a field is omitted.
 */
export function blankOrNullToNull<T extends z.ZodTypeAny>(schema: T) {
  return z.preprocess(
    (value) => (value === null || (typeof value === 'string' && value.trim() === '') ? null : value),
    schema.nullable().optional(),
  );
}

/**
 * Normalizes `null`, empty strings, and whitespace-only strings to `undefined`.
 */
export function blankOrNullToUndefined<T extends z.ZodTypeAny>(schema: T) {
  return z.preprocess(
    (value) =>
      value === null || (typeof value === 'string' && value.trim() === '') ? undefined : value,
    schema.optional(),
  );
}
