import type { PrismaClient } from '@prisma/client';
import type { FastifyPluginAsync } from 'fastify';
import { z } from 'zod';
import { buildRecap } from '../services/recap-service.js';
import { isLocalDay, windowShape } from './daily-posts.js';

export interface RecapRoutesOptions {
  prisma: PrismaClient;
}

const guildParam = z.object({ guildId: z.string().uuid() });
const windowQuery = z.object(windowShape).refine(isLocalDay, 'Not a local day');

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
      return reply.code(403).send({ error: 'Forbidden', message: 'You are not a member of this guild' });
    }
    return buildRecap(
      prisma,
      guildId,
      { localDate: query.data.localDate, dayStart: new Date(query.data.dayStart), dayEnd },
      request.user.id,
    );
  });
};
