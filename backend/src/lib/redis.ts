import { Redis, type RedisOptions } from 'ioredis';

export function parseRedisConnectionOptions(redisUrl: string): RedisOptions {
  const parsed = new URL(redisUrl);
  const dbIndex = parsed.pathname && parsed.pathname !== '/' ? Number(parsed.pathname.slice(1)) : 0;
  return {
    host: parsed.hostname,
    port: parsed.port ? Number(parsed.port) : 6379,
    username: parsed.username || undefined,
    password: parsed.password || undefined,
    db: Number.isFinite(dbIndex) ? dbIndex : 0,
    tls: parsed.protocol === 'rediss:' ? {} : undefined,
    maxRetriesPerRequest: null,
  };
}

export function createRedisClient(redisUrl: string): Redis {
  return new Redis(redisUrl, {
    maxRetriesPerRequest: 2,
    enableReadyCheck: true,
    lazyConnect: false,
  });
}

export async function invalidateGuildLeaderboardCache(redis: Redis | null, guildId: string): Promise<void> {
  if (!redis) return;
  try {
    const keys = [
      `guild:${guildId}:lb:all_time`,
      `guild:${guildId}:lb:monthly`,
      `guild:${guildId}:lb:streaks`,
    ];
    await redis.del(...keys);
  } catch {
    // Non-fatal cache invalidation failure
  }
}
