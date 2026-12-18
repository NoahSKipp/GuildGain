import type { PrismaClient } from '@prisma/client';
import type { FastifyPluginAsync } from 'fastify';
import type { Redis } from 'ioredis';

export interface HealthRoutesOptions {
  prisma: PrismaClient;
  redis: Redis | null;
}

export const healthRoutes: FastifyPluginAsync<HealthRoutesOptions> = async (fastify, opts) => {
  fastify.get('/health', async (_request, reply) => {
    let dbStatus = 'ok';
    let redisStatus = opts.redis ? 'ok' : 'disabled';

    try {
      await opts.prisma.$queryRaw`SELECT 1`;
    } catch {
      dbStatus = 'error';
    }

    if (opts.redis) {
      try {
        const pong = await opts.redis.ping();
        if (pong !== 'PONG') redisStatus = 'error';
      } catch {
        redisStatus = 'error';
      }
    }

    const healthy = dbStatus === 'ok' && (redisStatus === 'ok' || redisStatus === 'disabled');
    return reply.code(healthy ? 200 : 503).send({
      status: healthy ? 'ok' : 'degraded',
      db: dbStatus,
      redis: redisStatus,
      timestamp: new Date().toISOString(),
    });
  });
};
