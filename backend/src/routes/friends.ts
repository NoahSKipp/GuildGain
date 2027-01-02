import type { PrismaClient } from '@prisma/client';
import type { FastifyPluginAsync } from 'fastify';
import { z } from 'zod';
import { blankOrNullToUndefined } from '../lib/zod-helpers.js';
import { createNotification } from '../services/stakes.js';
import { liveStreak } from '../services/streak-service.js';

export interface FriendRoutesOptions {
  prisma: PrismaClient;
}

const requestFriendSchema = z
  .object({
    userId: blankOrNullToUndefined(z.string().uuid()),
    username: blankOrNullToUndefined(z.string().trim().min(2).max(64)),
  })
  .refine((v) => Boolean(v.userId || v.username), {
    message: 'Provide either userId or username',
  });

const requesterParamSchema = z.object({ requesterId: z.string().uuid() });
const friendParamSchema = z.object({ friendId: z.string().uuid() });

export const friendRoutes: FastifyPluginAsync<FriendRoutesOptions> = async (fastify, opts) => {
  fastify.addHook('preHandler', fastify.authenticate);

  fastify.get('/api/v1/friends', async (request) => {
    const userId = request.user.id;
    const rows = await opts.prisma.friendship.findMany({
      where: {
        OR: [{ requesterId: userId }, { addresseeId: userId }],
      },
      include: {
        requester: {
          select: { id: true, username: true, displayName: true, avatarUrl: true, totalXp: true, level: true, currentStreak: true, lastActivityDate: true, timezone: true },
        },
        addressee: {
          select: { id: true, username: true, displayName: true, avatarUrl: true, totalXp: true, level: true, currentStreak: true, lastActivityDate: true, timezone: true },
        },
      },
      orderBy: { updatedAt: 'desc' },
    });

    // The activity date only decides the streak; other people don't get to see it.
    const publicUser = ({ lastActivityDate, timezone, ...user }: (typeof rows)[number]['requester']) => ({
      ...user,
      currentStreak: liveStreak({ currentStreak: user.currentStreak, lastActivityDate, timezone }),
    });

    const accepted = [];
    const incoming = [];
    const outgoing = [];

    for (const row of rows) {
      if (row.status === 'ACCEPTED') {
        const friend = row.requesterId === userId ? row.addressee : row.requester;
        accepted.push({ ...publicUser(friend), since: row.updatedAt.toISOString() });
      } else if (row.status === 'PENDING') {
        if (row.addresseeId === userId) {
          incoming.push({ ...publicUser(row.requester), requestedAt: row.createdAt.toISOString() });
        } else {
          outgoing.push({ ...publicUser(row.addressee), requestedAt: row.createdAt.toISOString() });
        }
      }
    }

    return { accepted, incoming, outgoing };
  });

  fastify.post('/api/v1/friends/request', async (request, reply) => {
    const parsed = requestFriendSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'Validation Error', details: parsed.error.flatten() });
    }

    const target = parsed.data.userId
      ? await opts.prisma.user.findUnique({ where: { id: parsed.data.userId } })
      : await opts.prisma.user.findUnique({ where: { username: parsed.data.username!.toLowerCase() } });

    if (!target) {
      return reply.code(404).send({ error: 'Not Found', message: 'User not found' });
    }
    if (target.id === request.user.id) {
      return reply.code(400).send({ error: 'Bad Request', message: 'Cannot add yourself as a friend' });
    }

    const existing = await opts.prisma.friendship.findFirst({
      where: {
        OR: [
          { requesterId: request.user.id, addresseeId: target.id },
          { requesterId: target.id, addresseeId: request.user.id },
        ],
      },
    });

    if (existing) {
      if (existing.status === 'ACCEPTED') {
        return reply.code(409).send({ error: 'Conflict', message: 'Already friends' });
      }
      if (existing.status === 'PENDING' && existing.addresseeId === request.user.id) {
        const updated = await opts.prisma.friendship.update({
          where: {
            requesterId_addresseeId: {
              requesterId: existing.requesterId,
              addresseeId: existing.addresseeId,
            },
          },
          data: { status: 'ACCEPTED' },
        });
        return reply.code(200).send({ status: updated.status, friendId: target.id });
      }
      if (existing.status === 'DECLINED') {
        const recreated = await opts.prisma.friendship.update({
          where: {
            requesterId_addresseeId: {
              requesterId: existing.requesterId,
              addresseeId: existing.addresseeId,
            },
          },
          data: { status: 'PENDING' },
        });
        return reply.code(201).send({ status: recreated.status, targetUserId: target.id });
      }
      return reply.code(409).send({ error: 'Conflict', message: 'Friend request already exists' });
    }

    const friendship = await opts.prisma.friendship.create({
      data: {
        requesterId: request.user.id,
        addresseeId: target.id,
        status: 'PENDING',
      },
    });

    await createNotification(opts.prisma, {
      userId: target.id,
      type: 'FRIEND_REQUEST',
      title: 'New friend request',
      body: `${request.user.username} wants to be your friend.`,
      data: { requesterId: request.user.id },
    });

    return reply.code(201).send({
      requesterId: friendship.requesterId,
      addresseeId: friendship.addresseeId,
      status: friendship.status,
    });
  });

  fastify.post('/api/v1/friends/:requesterId/accept', async (request, reply) => {
    const parsed = requesterParamSchema.safeParse(request.params);
    if (!parsed.success) return reply.code(400).send({ error: 'Invalid requesterId' });

    const updated = await opts.prisma.friendship.updateMany({
      where: {
        requesterId: parsed.data.requesterId,
        addresseeId: request.user.id,
        status: 'PENDING',
      },
      data: { status: 'ACCEPTED' },
    });

    if (updated.count === 0) {
      return reply.code(404).send({ error: 'Not Found', message: 'Pending request not found' });
    }
    await createNotification(opts.prisma, {
      userId: parsed.data.requesterId,
      type: 'FRIEND_ACCEPTED',
      title: 'Friend request accepted',
      body: `${request.user.username} accepted your friend request.`,
      data: { friendId: request.user.id },
    });
    return { status: 'ACCEPTED', friendId: parsed.data.requesterId };
  });

  fastify.post('/api/v1/friends/:requesterId/decline', async (request, reply) => {
    const parsed = requesterParamSchema.safeParse(request.params);
    if (!parsed.success) return reply.code(400).send({ error: 'Invalid requesterId' });

    const updated = await opts.prisma.friendship.updateMany({
      where: {
        requesterId: parsed.data.requesterId,
        addresseeId: request.user.id,
        status: 'PENDING',
      },
      data: { status: 'DECLINED' },
    });

    if (updated.count === 0) {
      return reply.code(404).send({ error: 'Not Found', message: 'Pending request not found' });
    }
    return { status: 'DECLINED' };
  });

  fastify.delete('/api/v1/friends/:friendId', async (request, reply) => {
    const parsed = friendParamSchema.safeParse(request.params);
    if (!parsed.success) return reply.code(400).send({ error: 'Invalid friendId' });

    await opts.prisma.friendship.deleteMany({
      where: {
        OR: [
          { requesterId: request.user.id, addresseeId: parsed.data.friendId },
          { requesterId: parsed.data.friendId, addresseeId: request.user.id },
        ],
      },
    });
    return { deleted: true };
  });
};
