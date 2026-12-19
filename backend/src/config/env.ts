import { z } from 'zod';

const optionalUrl = z.preprocess(
  (v) => (typeof v === 'string' && v.trim() === '' ? undefined : v),
  z.string().url().optional(),
);

const optionalNonEmpty = z.preprocess(
  (v) => (typeof v === 'string' && v.trim() === '' ? undefined : v),
  z.string().min(1).optional(),
);

const envSchema = z.object({
  NODE_ENV: z.enum(['development', 'test', 'production']).default('development'),
  PORT: z.coerce.number().int().positive().default(8080),
  HOST: z.string().default('0.0.0.0'),
  APP_URL: z.string().default('http://127.0.0.1:8080'),
  PUBLIC_BASE_URL: z.string().default('http://127.0.0.1:8080'),
  DATABASE_URL: z.string().min(1),
  REDIS_URL: z.string().default('redis://127.0.0.1:6379'),
  JWT_SECRET: optionalNonEmpty,
  AUTHENTIK_ISSUER_URL: optionalUrl,
  AUTHENTIK_JWKS_URI: optionalUrl,
  AUTHENTIK_CLIENT_ID: optionalNonEmpty,
  AUTHENTIK_AUDIENCE: optionalNonEmpty,
  AUTHENTIK_WEB_CLIENT_ID: optionalNonEmpty,
  AUTHENTIK_WEB_CLIENT_SECRET: optionalNonEmpty,
  WEB_DIST_DIR: optionalNonEmpty,
  UPLOAD_DIR: z.string().default('/app/uploads'),
  UPLOAD_MAX_SIZE_MB: z.coerce.number().positive().default(5),
  CORS_ORIGINS: z.string().default('*'),
  LOG_LEVEL: z.enum(['fatal', 'error', 'warn', 'info', 'debug', 'trace', 'silent']).default('info'),
  TZ: z.string().default('Europe/Berlin'),
});

export type AppEnv = z.infer<typeof envSchema>;

export function loadEnv(overrides?: Partial<Record<string, string | undefined>>): AppEnv {
  const merged = { ...process.env, ...overrides };
  const parsed = envSchema.parse(merged);
  return {
    ...parsed,
    AUTHENTIK_AUDIENCE: parsed.AUTHENTIK_AUDIENCE || parsed.AUTHENTIK_CLIENT_ID,
    AUTHENTIK_WEB_CLIENT_ID: parsed.AUTHENTIK_WEB_CLIENT_ID || parsed.AUTHENTIK_CLIENT_ID,
  };
}
