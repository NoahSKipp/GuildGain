import { AuthMode, type PrismaClient } from '@prisma/client';
import type { FastifyPluginAsync } from 'fastify';
import { z } from 'zod';
import type { AppEnv } from '../config/env.js';
import {
  ANDROID_REDIRECT_URI,
  discoverOidcMetadata,
  getOrInitServerSettings,
  invalidateServerSettingsCache,
  normalizeBaseUrl,
  normalizeIssuerUrl,
} from '../services/server-settings-service.js';

export interface AdminRoutesOptions {
  prisma: PrismaClient;
  env: AppEnv;
}

const optionalUrlOrNull = z.preprocess(
  (v) => (typeof v === 'string' && v.trim() === '' ? null : v),
  z.string().url().nullable().optional(),
);

const optionalStringOrNull = z.preprocess(
  (v) => (typeof v === 'string' && v.trim() === '' ? null : v),
  z.string().trim().max(256).nullable().optional(),
);

const updateSettingsSchema = z.object({
  serverName: z.string().trim().min(1).max(64).optional(),
  publicBaseUrl: optionalUrlOrNull,
  authMode: z.nativeEnum(AuthMode).optional(),
  oidcEnabled: z.boolean().optional(),
  authentikIssuerUrl: optionalUrlOrNull,
  authentikJwksUri: optionalUrlOrNull,
  authentikAndroidClientId: optionalStringOrNull,
  authentikWebClientId: optionalStringOrNull,
  authentikWebClientSecret: optionalStringOrNull,
  apkDownloadUrl: z.string().url().optional(),
});

const testOidcSchema = z.object({
  issuerUrl: z.string().url(),
});

const userParamSchema = z.object({ userId: z.string().uuid() });
const updateUserAdminSchema = z.object({ isAdmin: z.boolean() });

function serializeAdminSettings(
  settings: Awaited<ReturnType<typeof getOrInitServerSettings>>,
  env: AppEnv,
) {
  const publicBaseUrl = normalizeBaseUrl(settings.publicBaseUrl || env.PUBLIC_BASE_URL);
  return {
    setupCompleted: settings.setupCompleted,
    serverName: settings.serverName,
    publicBaseUrl,
    authMode: settings.authMode,
    oidcEnabled: settings.oidcEnabled,
    authentikIssuerUrl: settings.authentikIssuerUrl,
    authentikJwksUri: settings.authentikJwksUri,
    authentikAndroidClientId: settings.authentikAndroidClientId,
    authentikWebClientId: settings.authentikWebClientId,
    hasWebClientSecret: Boolean(settings.authentikWebClientSecret),
    apkDownloadUrl: settings.apkDownloadUrl,
    webRedirectUri: `${publicBaseUrl}/auth/callback`,
    androidRedirectUri: ANDROID_REDIRECT_URI,
    updatedAt: settings.updatedAt.toISOString(),
  };
}

export const adminRoutes: FastifyPluginAsync<AdminRoutesOptions> = async (fastify, opts) => {
  fastify.addHook('preHandler', fastify.authenticate);
  fastify.addHook('preHandler', fastify.requireAdmin);

  fastify.get('/api/v1/admin/settings', async () => {
    const settings = await getOrInitServerSettings(opts.prisma, opts.env);
    return serializeAdminSettings(settings, opts.env);
  });

  fastify.patch('/api/v1/admin/settings', async (request, reply) => {
    const parsed = updateSettingsSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'Validation Error', details: parsed.error.flatten() });
    }

    const current = await getOrInitServerSettings(opts.prisma, opts.env);
    const data = parsed.data;

    const nextOidcEnabled = data.oidcEnabled ?? current.oidcEnabled;
    const nextAuthMode = data.authMode ?? current.authMode;
    const rawIssuer =
      data.authentikIssuerUrl !== undefined ? data.authentikIssuerUrl : current.authentikIssuerUrl;
    const nextIssuer = rawIssuer ? normalizeIssuerUrl(rawIssuer) : null;
    let nextJwksUri =
      data.authentikJwksUri !== undefined ? data.authentikJwksUri : current.authentikJwksUri;
    const nextAndroidClientId =
      data.authentikAndroidClientId !== undefined
        ? data.authentikAndroidClientId
        : current.authentikAndroidClientId;
    const nextWebClientId =
      data.authentikWebClientId !== undefined
        ? data.authentikWebClientId
        : current.authentikWebClientId ?? nextAndroidClientId;

    if (nextOidcEnabled && nextIssuer && (!nextJwksUri || data.authentikIssuerUrl !== undefined)) {
      if (data.authentikJwksUri === undefined) {
        try {
          const discovered = await discoverOidcMetadata(nextIssuer);
          nextJwksUri = discovered.jwksUri;
        } catch (err) {
          return reply.code(400).send({
            error: 'OIDC Discovery Failed',
            message:
              err instanceof Error
                ? `Could not auto-discover jwks_uri from ${nextIssuer}: ${err.message}`
                : 'Could not auto-discover jwks_uri from Authentik issuer',
          });
        }
      }
    }

    if (nextAuthMode === 'OIDC_ONLY') {
      if (!nextOidcEnabled || !nextIssuer || !nextJwksUri || !nextAndroidClientId) {
        return reply.code(400).send({
          error: 'Validation Error',
          message:
            'OIDC_ONLY requires OIDC enabled with a valid issuer URL, JWKS URI, and Android Client ID.',
        });
      }
    }

    if (nextOidcEnabled && (!nextIssuer || !nextJwksUri)) {
      return reply.code(400).send({
        error: 'Validation Error',
        message: 'Enabling Authentik OIDC requires a valid issuer URL and JWKS URI.',
      });
    }

    const updated = await opts.prisma.serverSettings.update({
      where: { id: 'default' },
      data: {
        ...(data.serverName !== undefined ? { serverName: data.serverName } : {}),
        ...(data.publicBaseUrl !== undefined
          ? { publicBaseUrl: data.publicBaseUrl ? normalizeBaseUrl(data.publicBaseUrl) : null }
          : {}),
        authMode: nextAuthMode,
        oidcEnabled: nextOidcEnabled,
        authentikIssuerUrl: nextIssuer,
        authentikJwksUri: nextJwksUri,
        authentikAndroidClientId: nextAndroidClientId,
        authentikWebClientId: nextWebClientId,
        ...(data.authentikWebClientSecret !== undefined
          ? { authentikWebClientSecret: data.authentikWebClientSecret }
          : {}),
        ...(data.apkDownloadUrl !== undefined ? { apkDownloadUrl: data.apkDownloadUrl } : {}),
      },
    });

    invalidateServerSettingsCache();
    return serializeAdminSettings(updated, opts.env);
  });

  fastify.post('/api/v1/admin/settings/test-oidc', async (request, reply) => {
    const parsed = testOidcSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'Validation Error', message: 'Enter a valid issuer URL.' });
    }
    try {
      const metadata = await discoverOidcMetadata(parsed.data.issuerUrl);
      return { ok: true, ...metadata };
    } catch (err) {
      return reply.code(502).send({
        error: 'Discovery Failed',
        message:
          err instanceof Error
            ? err.message
            : 'Unable to reach Authentik OIDC discovery document.',
      });
    }
  });

  fastify.get('/api/v1/admin/users', async () => {
    const users = await opts.prisma.user.findMany({
      orderBy: [{ isAdmin: 'desc' }, { createdAt: 'asc' }],
      select: {
        id: true,
        username: true,
        displayName: true,
        email: true,
        avatarUrl: true,
        isAdmin: true,
        authentikSub: true,
        level: true,
        totalXp: true,
        createdAt: true,
      },
    });
    return {
      users: users.map((u) => ({
        id: u.id,
        username: u.username,
        displayName: u.displayName,
        email: u.email,
        avatarUrl: u.avatarUrl,
        isAdmin: u.isAdmin,
        authType: u.authentikSub ? 'OIDC' : 'LOCAL',
        level: u.level,
        totalXp: u.totalXp,
        createdAt: u.createdAt.toISOString(),
      })),
    };
  });

  fastify.patch('/api/v1/admin/users/:userId', async (request, reply) => {
    const params = userParamSchema.safeParse(request.params);
    if (!params.success) return reply.code(400).send({ error: 'Invalid userId' });
    const body = updateUserAdminSchema.safeParse(request.body);
    if (!body.success) return reply.code(400).send({ error: 'Validation Error' });

    const target = await opts.prisma.user.findUnique({ where: { id: params.data.userId } });
    if (!target) return reply.code(404).send({ error: 'User not found' });

    if (!body.data.isAdmin && target.isAdmin) {
      const adminCount = await opts.prisma.user.count({ where: { isAdmin: true } });
      if (adminCount <= 1) {
        return reply.code(400).send({
          error: 'Bad Request',
          message: 'Cannot remove administrator privileges from the last admin account.',
        });
      }
    }

    const updated = await opts.prisma.user.update({
      where: { id: target.id },
      data: { isAdmin: body.data.isAdmin },
      select: {
        id: true,
        username: true,
        displayName: true,
        email: true,
        isAdmin: true,
        authentikSub: true,
        level: true,
        totalXp: true,
      },
    });

    return {
      ...updated,
      authType: updated.authentikSub ? 'OIDC' : 'LOCAL',
      authentikSub: undefined,
    };
  });
};
