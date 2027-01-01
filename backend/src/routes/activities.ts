import crypto from 'node:crypto';
import { MetricType, Prisma, type PrismaClient } from '@prisma/client';
import type { FastifyPluginAsync } from 'fastify';
import type { Redis } from 'ioredis';
import { z } from 'zod';
import {
  blankOrNullToNull,
  blankOrNullToUndefined,
  nullToUndefined,
} from '../lib/zod-helpers.js';
import { recalculateParticipantProgress } from '../services/competition-service.js';
import { addDays, dateIn } from '../services/day-service.js';
import { getPhotoStatus } from '../services/photo-policy.js';
import { recordActivityStreak } from '../services/streak-service.js';
import { calculateStrengthVolumeKg } from '../services/xp-engine.js';

export interface ActivityRoutesOptions {
  prisma: PrismaClient;
  redis: Redis | null;
}

const syncItemSchema = z.object({
  externalRecordId: z.string().trim().min(1).max(200),
  metricType: z.nativeEnum(MetricType),
  value: z.number().min(0).max(10_000_000),
  recordedAt: z.string().datetime(),
  metadata: z.record(z.unknown()).nullable().optional(),
});

const syncBatchSchema = z.object({
  records: z.array(syncItemSchema).max(500),
});

const manualActivitySchema = z.object({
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

const meActivitiesQuerySchema = z.object({
  limit: z.coerce.number().int().min(1).max(200).default(50),
  competitionId: z.string().uuid().optional(),
});

function isAggregateId(id: string): boolean {
  return id.startsWith('hc:agg:') || id.startsWith('hc:day:');
}

/** The date the phone stamped, unless it is more than a day from the server's own reckoning. */
function healthDate(stamped: unknown, recordedAt: Date, zone: string | null): string | null {
  if (!zone) return null;
  const date = dateIn(recordedAt, zone);
  return [addDays(date, -1), date, addDays(date, 1)].includes(stamped as string) ? (stamped as string) : date;
}

export const activityRoutes: FastifyPluginAsync<ActivityRoutesOptions> = async (fastify, opts) => {
  fastify.addHook('preHandler', fastify.authenticate);

  fastify.post('/api/v1/activities/sync', async (request, reply) => {
    const parsed = syncBatchSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'Validation Error', details: parsed.error.flatten() });
    }

    const userId = request.user.id;
    let inserted = 0;
    let skippedDuplicates = 0;
    const touchedMetrics = new Set<MetricType>();
    let latestTimestamp: Date | null = null;
    let latestDate = '';
    // The streak counts the player's own dates.
    const note = (localDate: string | null, at: Date) => {
      const date = localDate ?? at.toISOString().slice(0, 10);
      if (date > latestDate) latestDate = date;
    };

    // One lookup for the whole batch: most of a background sync is records we already have.
    const loadKnown = async () =>
      new Map(
        (
          await opts.prisma.activityLog.findMany({
            where: {
              userId,
              externalRecordId: { in: parsed.data.records.map((r) => r.externalRecordId) },
            },
            select: { id: true, value: true, externalRecordId: true },
          })
        ).map((log) => [log.externalRecordId, { id: log.id, value: log.value }]),
      );
    let known = await loadKnown();

    // New records are collected and written together.
    const pending = new Map<string, Prisma.ActivityLogCreateManyInput>();
    const insertPending = async () => {
      if (pending.size === 0) return;
      const { count } = await opts.prisma.activityLog.createMany({
        data: [...pending.values()],
        skipDuplicates: true,
      });
      inserted += count;
      // A concurrent sync may have stored some of them first.
      skippedDuplicates += pending.size - count;
      pending.clear();
    };

    for (const item of parsed.data.records) {
      const recordedAt = new Date(item.recordedAt);
      // A daily Health Connect total replaces the old one-row-per-record entries for that day
      // (same source of truth, so keeping both would double count). User-approved.
      if (item.externalRecordId.startsWith('hc:day:')) {
        const meta = (item.metadata ?? {}) as Record<string, unknown>;
        const dayStart = typeof meta.dayStart === 'string' ? new Date(meta.dayStart) : null;
        const dayEnd = typeof meta.dayEnd === 'string' ? new Date(meta.dayEnd) : null;
        if (dayStart && dayEnd && !Number.isNaN(dayStart.getTime()) && !Number.isNaN(dayEnd.getTime())) {
          // Anything queued for this day must be stored first, so it is replaced too.
          await insertPending();
          const replaced = await opts.prisma.activityLog.deleteMany({
            where: {
              userId,
              source: 'HEALTH_CONNECT',
              metricType: item.metricType,
              recordedAt: { gte: dayStart, lt: dayEnd },
              NOT: [
                { externalRecordId: { startsWith: 'hc:day:' } },
                { externalRecordId: { startsWith: 'hc:agg:' } },
              ],
            },
          });
          if (replaced.count > 0) known = await loadKnown();
        }
      }

      const queued = pending.get(item.externalRecordId);
      if (queued) {
        if (isAggregateId(item.externalRecordId) && queued.value !== item.value) {
          await insertPending();
          known = await loadKnown();
        } else {
          skippedDuplicates++;
          continue;
        }
      }

      const existing = known.get(item.externalRecordId);

      if (existing) {
        // Hourly aggregate buckets grow as more records arrive within the hour: update in place.
        if (isAggregateId(item.externalRecordId) && existing.value !== item.value) {
          await opts.prisma.activityLog.update({
            where: { id: existing.id },
            data: {
              value: item.value,
              recordedAt,
              metadata: (item.metadata ?? undefined) as Prisma.InputJsonValue | undefined,
            },
          });
          known.set(item.externalRecordId, { id: existing.id, value: item.value });
          note(healthDate(item.metadata?.localDate, recordedAt, request.user.timezone), recordedAt);
          touchedMetrics.add(item.metricType);
          if (!latestTimestamp || recordedAt > latestTimestamp) latestTimestamp = recordedAt;
          inserted++;
        } else {
          skippedDuplicates++;
        }
        continue;
      }

      pending.set(item.externalRecordId, {
        userId,
        competitionId: null,
        source: 'HEALTH_CONNECT',
        externalRecordId: item.externalRecordId,
        metricType: item.metricType,
        value: item.value,
        metadata: (item.metadata ?? undefined) as Prisma.InputJsonValue | undefined,
        recordedAt,
        localDate: healthDate(item.metadata?.localDate, recordedAt, request.user.timezone),
      });
      note(healthDate(item.metadata?.localDate, recordedAt, request.user.timezone), recordedAt);
      touchedMetrics.add(item.metricType);
      if (!latestTimestamp || recordedAt > latestTimestamp) {
        latestTimestamp = recordedAt;
      }
    }
    await insertPending();

    if (latestTimestamp) {
      await recordActivityStreak(opts.prisma, userId, latestDate);
    }

    const updatedCompetitions = await recalculateParticipantProgress(
      opts.prisma,
      opts.redis,
      userId,
      [...touchedMetrics],
    );

    return {
      inserted,
      skippedDuplicates,
      updatedCompetitions,
      syncedAt: new Date().toISOString(),
    };
  });

  fastify.post('/api/v1/activities/manual', async (request, reply) => {
    const parsed = manualActivitySchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'Validation Error', details: parsed.error.flatten() });
    }

    const data = parsed.data;
    let resolvedValue = data.value ?? 0;

    if (
      data.metricType === 'VOLUME_KG' &&
      data.sets !== undefined &&
      data.reps !== undefined &&
      data.weightKg !== undefined
    ) {
      resolvedValue = calculateStrengthVolumeKg(data.sets, data.reps, data.weightKg);
    } else if (
      data.metricType === 'REPS' &&
      resolvedValue <= 0 &&
      data.reps !== undefined
    ) {
      resolvedValue = (data.sets ?? 1) * data.reps;
    }

    if (resolvedValue <= 0) {
      return reply.code(400).send({
        error: 'Validation Error',
        message: 'Provide a positive value, sets/reps for REPS, or sets/reps/weightKg for VOLUME_KG',
      });
    }

    if (data.competitionId) {
      const comp = await opts.prisma.competition.findUnique({
        where: { id: data.competitionId },
        select: { id: true, photoPolicy: true, status: true },
      });
      // Logs for a tiebreaker come after the challenge, when its photos are closed.
      if (comp && comp.photoPolicy !== 'NONE' && comp.status !== 'COMPLETED') {
        if (comp.photoPolicy === 'EVERY_LOG') {
          const photo = data.progressPhotoId
            ? await opts.prisma.progressPhoto.findFirst({
                where: {
                  id: data.progressPhotoId,
                  userId: request.user.id,
                  competitionId: comp.id,
                },
                select: { id: true },
              })
            : null;
          if (!photo) {
            return reply.code(422).send({
              error: 'Photo Required',
              code: 'PHOTO_REQUIRED',
              message: 'This challenge requires a progress photo with every log.',
            });
          }
        } else {
          const status = await getPhotoStatus(opts.prisma, comp, request.user.id);
          if (!status.satisfied) {
            return reply.code(422).send({
              error: 'Photo Required',
              code: 'PHOTO_REQUIRED',
              message: status.message,
            });
          }
        }
      }
    }

    const recordedAt = data.recordedAt ? new Date(data.recordedAt) : new Date();
    const externalRecordId = `manual:${crypto.randomUUID()}`;

    const created = await opts.prisma.activityLog.create({
      data: {
        userId: request.user.id,
        competitionId: data.competitionId ?? null,
        source: 'MANUAL',
        externalRecordId,
        metricType: data.metricType,
        value: resolvedValue,
        metadata: {
          ...(data.exerciseName ? { exerciseName: data.exerciseName } : {}),
          ...(data.sets !== undefined ? { sets: data.sets } : {}),
          ...(data.reps !== undefined ? { reps: data.reps } : {}),
          ...(data.weightKg !== undefined ? { weightKg: data.weightKg } : {}),
          ...(data.progressPhotoId ? { progressPhotoId: data.progressPhotoId } : {}),
        },
        recordedAt,
        localDate: request.user.timezone ? dateIn(recordedAt, request.user.timezone) : null,
      },
    });

    await recordActivityStreak(
      opts.prisma,
      request.user.id,
      created.localDate ?? recordedAt.toISOString().slice(0, 10),
    );
    const updatedCompetitions = await recalculateParticipantProgress(
      opts.prisma,
      opts.redis,
      request.user.id,
      [data.metricType],
    );

    return reply.code(201).send({
      id: created.id,
      source: created.source,
      externalRecordId: created.externalRecordId,
      metricType: created.metricType,
      value: created.value,
      metadata: created.metadata,
      recordedAt: created.recordedAt.toISOString(),
      updatedCompetitions,
    });
  });

  fastify.get('/api/v1/activities/me', async (request, reply) => {
    const parsed = meActivitiesQuerySchema.safeParse(request.query);
    if (!parsed.success) return reply.code(400).send({ error: 'Invalid query' });

    let where: Prisma.ActivityLogWhereInput = { userId: request.user.id };
    if (parsed.data.competitionId) {
      // Every session that counts toward this challenge: same metric, inside its window,
      // logged for it or unscoped (e.g. synced).
      const comp = await opts.prisma.competition.findUnique({
        where: { id: parsed.data.competitionId },
        select: { id: true, metricType: true, startTime: true, endTime: true },
      });
      if (!comp) return reply.code(404).send({ error: 'Not Found' });
      where = {
        userId: request.user.id,
        metricType: comp.metricType,
        recordedAt: { gte: comp.startTime, lte: comp.endTime },
        OR: [{ competitionId: null }, { competitionId: comp.id }],
      };
    }

    const logs = await opts.prisma.activityLog.findMany({
      where,
      orderBy: { recordedAt: 'desc' },
      take: parsed.data.limit,
    });

    return {
      activities: logs.map((l) => ({
        id: l.id,
        competitionId: l.competitionId,
        source: l.source,
        externalRecordId: l.externalRecordId,
        metricType: l.metricType,
        value: l.value,
        metadata: l.metadata,
        recordedAt: l.recordedAt.toISOString(),
      })),
    };
  });

  fastify.delete('/api/v1/activities/:activityId', async (request, reply) => {
    const parsed = z.object({ activityId: z.string().uuid() }).safeParse(request.params);
    if (!parsed.success) return reply.code(400).send({ error: 'Invalid id' });

    const log = await opts.prisma.activityLog.findFirst({
      where: { id: parsed.data.activityId, userId: request.user.id },
      select: { id: true, source: true, metricType: true, recordedAt: true },
    });
    if (!log) return reply.code(404).send({ error: 'Not Found' });
    if (log.source !== 'MANUAL') {
      return reply.code(403).send({
        error: 'Forbidden',
        message: 'Only sessions you logged yourself can be removed.',
      });
    }

    const settled = await opts.prisma.competition.findFirst({
      where: {
        status: 'COMPLETED',
        metricType: log.metricType,
        startTime: { lte: log.recordedAt },
        endTime: { gte: log.recordedAt },
        participants: { some: { userId: request.user.id } },
      },
      select: { id: true },
    });
    if (settled) {
      return reply.code(409).send({
        error: 'Conflict',
        message: 'This session belongs to a finished challenge and can no longer be removed.',
      });
    }

    await opts.prisma.activityLog.delete({ where: { id: log.id } });
    await recalculateParticipantProgress(opts.prisma, opts.redis, request.user.id, [log.metricType]);
    return reply.code(204).send();
  });
};
