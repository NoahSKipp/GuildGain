import fs from 'node:fs/promises';
import path from 'node:path';
import cors from '@fastify/cors';
import multipart from '@fastify/multipart';
import rateLimit from '@fastify/rate-limit';
import staticFiles from '@fastify/static';
import swagger from '@fastify/swagger';
import swaggerUi from '@fastify/swagger-ui';
import type { PrismaClient } from '@prisma/client';
import Fastify, { type FastifyInstance } from 'fastify';
import type { Redis } from 'ioredis';
import type { AppEnv } from './config/env.js';
import {
  startCompetitionScheduler,
  type CompetitionScheduler,
} from './jobs/competition-scheduler.js';
import { getPrisma } from './lib/prisma.js';
import { createRedisClient } from './lib/redis.js';
import { authPlugin } from './plugins/auth.js';
import { activityRoutes } from './routes/activities.js';
import { adminRoutes } from './routes/admin.js';
import { competitionRoutes } from './routes/competitions.js';
import { friendRoutes } from './routes/friends.js';
import { dailyPostRoutes } from './routes/daily-posts.js';
import { recapRoutes } from './routes/recap.js';
import { guildRoutes } from './routes/guilds.js';
import { healthRoutes } from './routes/health.js';
import { logRequestRoutes } from './routes/log-requests.js';
import { socialRoutes } from './routes/social.js';
import { templateRoutes } from './routes/templates.js';
import { userRoutes } from './routes/users.js';
import { webAuthRoutes } from './routes/web-auth.js';

async function resolveWebDistDir(configured?: string): Promise<string | null> {
  const candidates = [
    ...(configured ? [path.resolve(configured)] : []),
    path.resolve(process.cwd(), 'public'),
    path.resolve(process.cwd(), '../web/dist'),
  ];
  for (const dir of candidates) {
    try {
      await fs.access(path.join(dir, 'index.html'));
      return dir;
    } catch {
      // Try next candidate
    }
  }
  return null;
}

export interface BuildAppOptions {
  env: AppEnv;
  prisma?: PrismaClient;
  redis?: Redis | null;
  enableScheduler?: boolean;
  enableRateLimit?: boolean;
}

export async function buildApp(options: BuildAppOptions): Promise<FastifyInstance> {
  const { env } = options;
  const prisma = options.prisma ?? getPrisma(env.DATABASE_URL);
  const ownsPrisma = !options.prisma;

  let redis: Redis | null = null;
  let ownsRedis = false;
  if (options.redis !== undefined) {
    redis = options.redis;
  } else {
    redis = createRedisClient(env.REDIS_URL);
    ownsRedis = true;
  }

  const app = Fastify({
    logger:
      env.LOG_LEVEL === 'silent'
        ? false
        : {
            level: env.LOG_LEVEL,
          },
    trustProxy: true,
  });

  await fs.mkdir(path.join(env.UPLOAD_DIR, 'avatars'), { recursive: true });

  await app.register(cors, {
    origin: env.CORS_ORIGINS === '*' ? true : env.CORS_ORIGINS.split(',').map((s) => s.trim()),
    credentials: true,
  });

  if (options.enableRateLimit !== false) {
    await app.register(rateLimit, {
      max: 180,
      timeWindow: '1 minute',
      redis: redis ?? undefined,
    });
  }

  await app.register(multipart, {
    limits: {
      files: 1,
      fileSize: Math.round(env.UPLOAD_MAX_SIZE_MB * 1024 * 1024),
    },
  });

  await app.register(staticFiles, {
    root: path.resolve(env.UPLOAD_DIR),
    prefix: '/uploads/',
    decorateReply: false,
    // Upload names are random and never reused, so clients can keep them.
    maxAge: '1y',
    immutable: true,
  });

  await app.register(swagger, {
    openapi: {
      info: {
        title: 'GuildGain API',
        version: '0.1.0',
        description: 'Self-hosted gamified social fitness competition REST API',
      },
      components: {
        securitySchemes: {
          BearerAuth: {
            type: 'http',
            scheme: 'bearer',
            bearerFormat: 'JWT',
          },
        },
      },
    },
  });

  await app.register(swaggerUi, {
    routePrefix: '/docs',
  });

  await app.register(authPlugin, { env, prisma });

  let scheduler: CompetitionScheduler | null = null;
  if (options.enableScheduler !== false && redis) {
    scheduler = await startCompetitionScheduler({
      redisUrl: env.REDIS_URL,
      prisma,
      redis,
      logger: app.log,
    });
  }

  await app.register(healthRoutes, { prisma, redis });
  await app.register(webAuthRoutes, { env, prisma });
  await app.register(adminRoutes, { env, prisma });
  await app.register(userRoutes, { prisma, env });
  await app.register(friendRoutes, { prisma });
  await app.register(guildRoutes, { prisma, redis, env });
  await app.register(templateRoutes, { prisma });
  await app.register(competitionRoutes, {
    prisma,
    redis,
    schedulerHooks: scheduler
      ? { scheduleLifecycle: scheduler.scheduleCompetitionLifecycle }
      : undefined,
  });
  await app.register(activityRoutes, { prisma, redis });
  await app.register(logRequestRoutes, { prisma, redis });
  await app.register(socialRoutes, { prisma, env });
  await app.register(dailyPostRoutes, { prisma });
  await app.register(recapRoutes, { prisma });

  const webDistDir = await resolveWebDistDir(env.WEB_DIST_DIR);
  if (webDistDir) {
    const indexHtml = await fs.readFile(path.join(webDistDir, 'index.html'), 'utf-8');
    await app.register(staticFiles, {
      root: webDistDir,
      prefix: '/',
      decorateReply: false,
      index: ['index.html'],
      wildcard: false,
    });

    app.setNotFoundHandler((request, reply) => {
      const cleanPath = request.url.split('?')[0] || '/';
      const isApiOrDocs =
        cleanPath.startsWith('/api/') ||
        cleanPath.startsWith('/uploads/') ||
        cleanPath.startsWith('/docs') ||
        cleanPath === '/health';
      if (request.method === 'GET' && !isApiOrDocs) {
        return reply.code(200).type('text/html; charset=utf-8').send(indexHtml);
      }
      return reply.code(404).send({ error: 'Not Found', message: 'Route not found' });
    });
  }

  app.setErrorHandler((err, request, reply) => {
    request.log.error({ err }, 'Unhandled request error');
    const statusCode =
      typeof (err as { statusCode?: number }).statusCode === 'number'
        ? (err as { statusCode: number }).statusCode
        : 500;
    return reply.code(statusCode).send({
      error: statusCode >= 500 ? 'Internal Server Error' : err.name || 'Error',
      message: statusCode >= 500 ? 'An unexpected error occurred' : err.message,
    });
  });

  app.addHook('onClose', async () => {
    if (scheduler) await scheduler.close();
    if (ownsRedis && redis) await redis.quit();
    if (ownsPrisma) await prisma.$disconnect();
  });

  return app;
}
