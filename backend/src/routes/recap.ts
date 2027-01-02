import { Prisma, type PrismaClient } from '@prisma/client';
import type { FastifyPluginAsync } from 'fastify';
import { z } from 'zod';
import { personSelect } from '../services/daily-post-service.js';
import { addDays, startOfDate } from '../services/day-service.js';
import { buildRecap, describeRoast, missedDay, ROAST_WINDOW_MS } from '../services/recap-service.js';
import { createNotification } from '../services/stakes.js';
import { isLocalDay, windowShape } from './daily-posts.js';

export interface RecapRoutesOptions {
  prisma: PrismaClient;
}

const guildParam = z.object({ guildId: z.string().uuid() });
const windowQuery = z.object(windowShape).refine(isLocalDay, 'Not a local day');
const roastParam = z.object({ guildId: z.string().uuid(), roastId: z.string().uuid() });
const roastBody = z
  .object({
    ...windowShape,
    targetUserId: z.string().uuid(),
    text: z.string().trim().min(1).max(140),
  })
  .refine(isLocalDay, 'Not a local day');

const NOT_A_MEMBER = { error: 'Forbidden', message: 'You are not a member of this guild' };

export const recapRoutes: FastifyPluginAsync<RecapRoutesOptions> = async (fastify, opts) => {
  fastify.addHook('preHandler', fastify.authenticate);
  const { prisma } = opts;

  async function isMember(guildId: string, userId: string): Promise<boolean> {
    return (await prisma.guildMember.findFirst({ where: { guildId, userId } })) != null;
  }

  fastify.get('/api/v1/guilds/:guildId/recap', async (request, reply) => {
    const params = guildParam.safeParse(request.params);
    const query = windowQuery.safeParse(request.query);
    if (!params.success || !query.success) return reply.code(400).send({ error: 'Bad Request' });
    const dayEnd = new Date(query.data.dayEnd);
    if (dayEnd.getTime() > Date.now()) {
      return reply.code(400).send({ error: 'Bad Request', message: 'That day has not ended yet.' });
    }
    const { guildId } = params.data;
    if (!(await isMember(guildId, request.user.id))) {
      return reply.code(403).send(NOT_A_MEMBER);
    }
    return buildRecap(
      prisma,
      guildId,
      { localDate: query.data.localDate, dayStart: new Date(query.data.dayStart), dayEnd },
      request.user.id,
    );
  });

  fastify.post('/api/v1/guilds/:guildId/recap/roasts', async (request, reply) => {
    const params = guildParam.safeParse(request.params);
    const body = roastBody.safeParse(request.body);
    if (!params.success || !body.success) {
      return reply.code(400).send({ error: 'Bad Request', message: 'Write up to 140 characters.' });
    }
    const { guildId } = params.data;
    const { localDate, targetUserId, text } = body.data;
    const authorId = request.user.id;
    const dayEnd = new Date(body.data.dayEnd);
    if (!(await isMember(guildId, authorId))) return reply.code(403).send(NOT_A_MEMBER);
    // Their day ends where they are, not where the roaster is.
    const target = await prisma.user.findUnique({ where: { id: targetUserId }, select: { timezone: true } });
    const theirEnd = target?.timezone ? startOfDate(addDays(localDate, 1), target.timezone) : dayEnd;
    if (targetUserId === authorId || theirEnd.getTime() > Date.now()) {
      return reply.code(400).send({ error: 'Bad Request', message: 'You cannot roast that.' });
    }
    if (Date.now() >= theirEnd.getTime() + ROAST_WINDOW_MS) {
      return reply.code(409).send({ error: 'Conflict', message: 'Only yesterday can be roasted.' });
    }
    const window = { localDate, dayStart: new Date(body.data.dayStart), dayEnd };
    if (!(await missedDay(prisma, guildId, window, targetUserId))) {
      return reply.code(409).send({ error: 'Conflict', message: 'They did not miss that day.' });
    }

    const key = { guildId, localDate, authorId, targetId: targetUserId };
    const include = { author: { select: personSelect } };
    try {
      const roast = await prisma.$transaction(async (tx) => {
        const created = await tx.guildRoast.create({ data: { ...key, text }, include });
        await createNotification(tx, {
          userId: targetUserId,
          type: 'ROAST',
          title: `${created.author.username} roasted you`,
          body: text,
          data: { guildId, localDate, roastId: created.id },
        });
        return created;
      });
      return reply.code(201).send(describeRoast(roast, authorId));
    } catch (error) {
      if (!(error instanceof Prisma.PrismaClientKnownRequestError && error.code === 'P2002')) throw error;
    }
    // Already roasted them that day: swap the line without notifying again.
    const roast = await prisma.guildRoast.update({
      where: { guildId_localDate_authorId_targetId: key },
      data: { text },
      include,
    });
    await prisma.notification.updateMany({
      where: { userId: targetUserId, type: 'ROAST', data: { path: ['roastId'], equals: roast.id } },
      data: { body: text },
    });
    return describeRoast(roast, authorId);
  });

  fastify.delete('/api/v1/guilds/:guildId/recap/roasts/:roastId', async (request, reply) => {
    const params = roastParam.safeParse(request.params);
    if (!params.success) return reply.code(400).send({ error: 'Bad Request' });
    const { guildId, roastId } = params.data;
    const userId = request.user.id;
    if (!(await isMember(guildId, userId))) return reply.code(403).send(NOT_A_MEMBER);
    const roast = await prisma.guildRoast.findFirst({ where: { id: roastId, guildId } });
    if (!roast) return reply.code(404).send({ error: 'Not Found' });
    if (roast.authorId !== userId && roast.targetId !== userId) {
      return reply.code(403).send({ error: 'Forbidden', message: 'Not your roast to remove.' });
    }
    await prisma.$transaction([
      prisma.guildRoast.delete({ where: { id: roast.id } }),
      prisma.notification.deleteMany({
        where: { userId: roast.targetId, type: 'ROAST', data: { path: ['roastId'], equals: roast.id } },
      }),
    ]);
    return reply.code(204).send();
  });
};
