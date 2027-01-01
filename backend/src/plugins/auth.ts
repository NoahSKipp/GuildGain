import crypto from 'node:crypto';
import type { PrismaClient, User } from '@prisma/client';
import type { FastifyPluginAsync, FastifyReply, FastifyRequest } from 'fastify';
import { createRemoteJWKSet, decodeJwt, jwtVerify, type JWTPayload } from 'jose';
import type { AppEnv } from '../config/env.js';
import { recordTimezone } from '../services/timezone-service.js';
import {
  getOrInitServerSettings,
  LOCAL_JWT_ISSUER,
  verifyLocalToken,
} from '../services/server-settings-service.js';

declare module 'fastify' {
  interface FastifyRequest {
    user: User;
    tokenPayload: JWTPayload;
  }
  interface FastifyInstance {
    authenticate: (request: FastifyRequest, reply: FastifyReply) => Promise<void>;
    requireAdmin: (request: FastifyRequest, reply: FastifyReply) => Promise<void>;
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
  const oidcPicture =
    typeof payload.picture === 'string' && payload.picture.startsWith('http')
      ? payload.picture
      : null;

  const existing = await prisma.user.findUnique({ where: { authentikSub: sub } });
  if (existing) {
    const shouldUpdateAvatar =
      oidcPicture !== null && (!existing.avatarUrl || !existing.avatarUrl.startsWith('/uploads/'));
    if (existing.email !== email || (shouldUpdateAvatar && existing.avatarUrl !== oidcPicture)) {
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

  const adminCount = await prisma.user.count({ where: { isAdmin: true } });

  return prisma.user.create({
    data: {
      authentikSub: sub,
      username: candidateUsername,
      displayName,
      email,
      avatarUrl: oidcPicture,
      isAdmin: adminCount === 0,
    },
  });
}

export interface AuthPluginOptions {
  env: AppEnv;
  prisma: PrismaClient;
}

const authPluginImpl: FastifyPluginAsync<AuthPluginOptions> = async (fastify, opts) => {
  const jwksCache = new Map<string, ReturnType<typeof createRemoteJWKSet>>();

  function getJwks(jwksUri: string) {
    let remote = jwksCache.get(jwksUri);
    if (!remote) {
      remote = createRemoteJWKSet(new URL(jwksUri));
      jwksCache.set(jwksUri, remote);
    }
    return remote;
  }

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
      const settings = await getOrInitServerSettings(opts.prisma, opts.env);
      const unverified = decodeJwt(token);

      if (unverified.iss === LOCAL_JWT_ISSUER) {
        if (!settings.localJwtSecret) {
          throw new Error('Local JWT secret not initialized');
        }
        const payload = await verifyLocalToken(token, settings.localJwtSecret, 'local_access');
        const userId = typeof payload.sub === 'string' ? payload.sub : '';
        if (!userId) {
          throw new Error('Local JWT missing sub claim');
        }
        const user = await opts.prisma.user.findUnique({ where: { id: userId } });
        if (!user) {
          throw new Error('User account no longer exists');
        }
        request.user = await recordTimezone(opts.prisma, user, request.headers['x-timezone']);
        request.tokenPayload = payload;
        return;
      }

      if (!settings.oidcEnabled || !settings.authentikIssuerUrl || !settings.authentikJwksUri) {
        throw new Error('OIDC authentication is not configured on this server');
      }

      const issuerWithSlash = settings.authentikIssuerUrl.endsWith('/')
        ? settings.authentikIssuerUrl
        : `${settings.authentikIssuerUrl}/`;
      const issuerWithoutSlash = issuerWithSlash.slice(0, -1);

      const allowedAudiences = [
        ...new Set(
          [
            settings.authentikAndroidClientId,
            settings.authentikWebClientId,
            opts.env.AUTHENTIK_AUDIENCE,
            opts.env.AUTHENTIK_CLIENT_ID,
            opts.env.AUTHENTIK_WEB_CLIENT_ID,
          ].filter((v): v is string => Boolean(v && v.trim().length > 0)),
        ),
      ];

      const { payload } = await jwtVerify(token, getJwks(settings.authentikJwksUri), {
        issuer: [issuerWithSlash, issuerWithoutSlash],
        ...(allowedAudiences.length > 0 ? { audience: allowedAudiences } : {}),
      });

      const user = await provisionOrSyncUser(opts.prisma, payload);
      request.user = await recordTimezone(opts.prisma, user, request.headers['x-timezone']);
      request.tokenPayload = payload;
    } catch (err) {
      request.log.warn({ err }, 'JWT verification failed');
      return reply.code(401).send({ error: 'Unauthorized', message: 'Invalid or expired access token' });
    }
  });

  fastify.decorate('requireAdmin', async (request: FastifyRequest, reply: FastifyReply) => {
    if (!request.user?.isAdmin) {
      return reply.code(403).send({
        error: 'Forbidden',
        message: 'Administrator privileges are required for this action',
      });
    }
  });
};

// Expose `authenticate` and `requireAdmin` decorators to sibling route plugins
export const authPlugin: FastifyPluginAsync<AuthPluginOptions> = Object.assign(authPluginImpl, {
  [Symbol.for('skip-override')]: true,
});
