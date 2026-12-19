import crypto from 'node:crypto';
import type { PrismaClient, User } from '@prisma/client';
import type { FastifyPluginAsync, FastifyReply, FastifyRequest } from 'fastify';
import { createRemoteJWKSet, jwtVerify, type JWTPayload } from 'jose';
import type { AppEnv } from '../config/env.js';

declare module 'fastify' {
  interface FastifyRequest {
    user: User;
    tokenPayload: JWTPayload;
  }
  interface FastifyInstance {
    authenticate: (request: FastifyRequest, reply: FastifyReply) => Promise<void>;
  }
}

function sanitizeUsername(raw: string): string {
  const cleaned = raw
    .toLowerCase()
    .replace(/[^a-z0-9_.-]/g, '_')
    .replace(/_+/g, '_')
    .replace(/^[_.-]+|[_.-]+$/g, '')
    .slice(0, 24);
  return cleaned.length >= 3 ? cleaned : `athlete_${crypto.randomBytes(3).toString('hex')}`;
}

async function provisionOrSyncUser(prisma: PrismaClient, payload: JWTPayload): Promise<User> {
  const sub = typeof payload.sub === 'string' ? payload.sub : '';
  if (!sub) {
    throw new Error('JWT missing required sub claim');
  }

  const preferredUsername =
    typeof payload.preferred_username === 'string'
      ? payload.preferred_username
      : typeof payload.nickname === 'string'
        ? payload.nickname
        : typeof payload.email === 'string'
          ? payload.email.split('@')[0]
          : `user_${sub.slice(0, 8)}`;

  const displayName =
    typeof payload.name === 'string' && payload.name.trim().length > 0
      ? payload.name.trim().slice(0, 64)
      : preferredUsername.slice(0, 64);

  const email = typeof payload.email === 'string' ? payload.email : null;
  const oidcPicture = typeof payload.picture === 'string' && payload.picture.startsWith('http') ? payload.picture : null;

  const existing = await prisma.user.findUnique({ where: { authentikSub: sub } });
  if (existing) {
    const shouldUpdateAvatar =
      oidcPicture !== null && (!existing.avatarUrl || !existing.avatarUrl.startsWith('/uploads/'));
    if (
      existing.email !== email ||
      (shouldUpdateAvatar && existing.avatarUrl !== oidcPicture)
    ) {
      return prisma.user.update({
        where: { id: existing.id },
        data: {
          email,
          ...(shouldUpdateAvatar ? { avatarUrl: oidcPicture } : {}),
        },
      });
    }
    return existing;
  }

  let candidateUsername = sanitizeUsername(preferredUsername);
  const collision = await prisma.user.findUnique({ where: { username: candidateUsername } });
  if (collision) {
    candidateUsername = `${candidateUsername.slice(0, 18)}_${crypto.randomBytes(2).toString('hex')}`;
  }

  return prisma.user.create({
    data: {
      authentikSub: sub,
      username: candidateUsername,
      displayName,
      email,
      avatarUrl: oidcPicture,
    },
  });
}

export interface AuthPluginOptions {
  env: AppEnv;
  prisma: PrismaClient;
}

const authPluginImpl: FastifyPluginAsync<AuthPluginOptions> = async (fastify, opts) => {
  const jwks = createRemoteJWKSet(new URL(opts.env.AUTHENTIK_JWKS_URI));

  // Normalize issuer matching with and without trailing slash
  const issuerWithSlash = opts.env.AUTHENTIK_ISSUER_URL.endsWith('/')
    ? opts.env.AUTHENTIK_ISSUER_URL
    : `${opts.env.AUTHENTIK_ISSUER_URL}/`;
  const issuerWithoutSlash = issuerWithSlash.slice(0, -1);

  fastify.decorate('authenticate', async (request: FastifyRequest, reply: FastifyReply) => {
    const authHeader = request.headers.authorization;
    if (!authHeader || !authHeader.startsWith('Bearer ')) {
      return reply.code(401).send({ error: 'Unauthorized', message: 'Missing Bearer access token' });
    }

    const token = authHeader.slice('Bearer '.length).trim();
    if (!token) {
      return reply.code(401).send({ error: 'Unauthorized', message: 'Empty Bearer access token' });
    }

    try {
      const allowedAudiences = [
        ...new Set([
          opts.env.AUTHENTIK_AUDIENCE,
          opts.env.AUTHENTIK_CLIENT_ID,
          opts.env.AUTHENTIK_WEB_CLIENT_ID,
        ]),
      ];
      const { payload } = await jwtVerify(token, jwks, {
        issuer: [issuerWithSlash, issuerWithoutSlash],
        audience: allowedAudiences,
      });

      const user = await provisionOrSyncUser(opts.prisma, payload);
      request.user = user;
      request.tokenPayload = payload;
    } catch (err) {
      request.log.warn({ err }, 'JWT verification failed');
      return reply.code(401).send({ error: 'Unauthorized', message: 'Invalid or expired access token' });
    }
  });
};

// Expose `authenticate` decorator to sibling route plugins without adding a fastify-plugin dependency
export const authPlugin: FastifyPluginAsync<AuthPluginOptions> = Object.assign(authPluginImpl, {
  [Symbol.for('skip-override')]: true,
});
