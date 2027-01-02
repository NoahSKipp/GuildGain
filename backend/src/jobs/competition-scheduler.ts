import type { PrismaClient } from '@prisma/client';
import { Queue, Worker, type Job } from 'bullmq';
import type { FastifyBaseLogger } from 'fastify';
import type { Redis } from 'ioredis';
import { parseRedisConnectionOptions } from '../lib/redis.js';
import {
  activateDueCompetitions,
  settleExpiredCompetitions,
  settleIfDue,
} from '../services/competition-service.js';
import { closeDueLogRequests } from '../services/log-request-service.js';
import { adoptPersonalDays } from '../services/personal-days-upgrade.js';
import { advanceDueTiebreakers } from '../services/tiebreaker-service.js';

export const COMPETITION_QUEUE_NAME = 'competition-lifecycle';

interface LifecycleJobData {
  competitionId?: string;
}

export interface CompetitionScheduler {
  scheduleCompetitionLifecycle: (competitionId: string, startTime: Date, endTime: Date) => Promise<void>;
  close: () => Promise<void>;
}

export async function startCompetitionScheduler(params: {
  redisUrl: string;
  prisma: PrismaClient;
  redis: Redis | null;
  logger: FastifyBaseLogger;
}): Promise<CompetitionScheduler> {
  try {
    const adopted = await adoptPersonalDays(params.prisma, params.redis);
    if (adopted > 0) params.logger.info({ adopted }, "Running challenges now follow each player's own days");
  } catch (err) {
    params.logger.error({ err }, 'Moving running challenges to personal days failed; the next start tries again');
  }

  const connection = parseRedisConnectionOptions(params.redisUrl);
  const queue = new Queue<LifecycleJobData>(COMPETITION_QUEUE_NAME, {
    connection,
    defaultJobOptions: {
      removeOnComplete: 100,
      removeOnFail: 200,
      attempts: 3,
      backoff: { type: 'exponential', delay: 2000 },
    },
  });

  const worker = new Worker<LifecycleJobData>(
    COMPETITION_QUEUE_NAME,
    async (job: Job<LifecycleJobData>) => {
      switch (job.name) {
        case 'sweep': {
          const activated = await activateDueCompetitions(params.prisma);
          await closeDueLogRequests(params.prisma, params.redis);
          const settled = await settleExpiredCompetitions(params.prisma, params.redis);
          await advanceDueTiebreakers(params.prisma, params.redis);
          if (activated > 0 || settled > 0) {
            params.logger.info({ activated, settled }, 'Competition lifecycle sweep completed');
          }
          break;
        }
        case 'activate': {
          await activateDueCompetitions(params.prisma);
          break;
        }
        case 'settle': {
          if (job.data.competitionId) {
            await settleIfDue(params.prisma, params.redis, job.data.competitionId);
          } else {
            await settleExpiredCompetitions(params.prisma, params.redis);
          }
          break;
        }
        default:
          params.logger.warn({ jobName: job.name }, 'Unknown competition lifecycle job');
      }
    },
    { connection, concurrency: 2 },
  );

  worker.on('failed', (job, err) => {
    params.logger.error({ jobId: job?.id, name: job?.name, err }, 'Competition lifecycle job failed');
  });

  // Register repeatable 60-second safety sweep
  await queue.add(
    'sweep',
    {},
    {
      repeat: { every: 60_000 },
      jobId: 'competition-lifecycle-sweep',
    },
  );

  return {
    async scheduleCompetitionLifecycle(competitionId: string, startTime: Date, endTime: Date) {
      const now = Date.now();
      const startDelay = startTime.getTime() - now;
      if (startDelay > 0) {
        await queue.add(
          'activate',
          { competitionId },
          { delay: startDelay, jobId: `activate:${competitionId}` },
        );
      }
      const endDelay = Math.max(0, endTime.getTime() - now);
      await queue.add(
        'settle',
        { competitionId },
        { delay: endDelay, jobId: `settle:${competitionId}` },
      );
    },
    async close() {
      await worker.close();
      await queue.close();
    },
  };
}
