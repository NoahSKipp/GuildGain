import { AuthMode, type PrismaClient } from '@prisma/client';
import type { FastifyPluginAsync } from 'fastify';
import { decodeJwt } from 'jose';
import { z } from 'zod';
import type { AppEnv } from '../config/env.js';
import {
  discoverOidcMetadata,
  getOrInitServerSettings,
  hashPassword,
  invalidateServerSettingsCache,
  LOCAL_ACCESS_TTL_SECONDS,
  LOCAL_JWT_ISSUER,
  normalizeBaseUrl,
  normalizeIssuerUrl,
  signLocalAccessToken,
  signLocalRefreshToken,
  toPublicServerConfig,
  verifyLocalToken,
  verifyPassword,
  type OidcDiscoveryMetadata,
} from '../services/server-settings-service.js';

export interface WebAuthRoutesOptions {
  env: AppEnv;
  prisma: PrismaClient;
}

const DISCOVERY_CACHE_TTL_MS = 5 * 60_000;

const tokenExchangeSchema = z.object({
  code: z.string().min(1),
  codeVerifier: z.string().min(1),
  redirectUri: z.string().url(),
});

const refreshTokenSchema = z.object({
  refreshToken: z.string().min(1),
});

const optionalUrl = z.preprocess(
  (v) => (typeof v === 'string' && v.trim() === '' ? undefined : v),
  z.string().url().optional(),
);

const optionalString = z.preprocess(
  (v) => (typeof v === 'string' && v.trim() === '' ? undefined : v),
  z.string().trim().max(256).optional(),
);

const bootstrapSchema = z.object({
  serverName: z.string().trim().min(1).max(64).default('GuildGain'),
  publicBaseUrl: optionalUrl,
  adminUsername: z
    .string()
    .trim()
    .min(3)
    .max(32)
    .regex(/^[a-zA-Z0-9_.-]+$/, 'Username may only contain letters, numbers, _, ., -'),
  adminDisplayName: z.string().trim().min(1).max(64),
  adminEmail: z.preprocess(
    (v) => (typeof v === 'string' && v.trim() === '' ? undefined : v),
    z.string().email().optional(),
  ),
  adminPassword: z.string().min(8).max(128),
  authMode: z.nativeEnum(AuthMode).default('LOCAL_AND_OIDC'),
  oidcEnabled: z.boolean().default(false),
  authentikIssuerUrl: optionalUrl,
  authentikJwksUri: optionalUrl,
  authentikAndroidClientId: optionalString,
  authentikWebClientId: optionalString,
  authentikWebClientSecret: optionalString,
});

const localLoginSchema = z.object({
  username: z.string().trim().min(1),
  password: z.string().min(1),
});

const localRegisterSchema = z.object({
  username: z
    .string()
    .trim()
    .min(3)
    .max(32)
    .regex(/^[a-zA-Z0-9_.-]+$/, 'Username may only contain letters, numbers, _, ., -'),
  displayName: z.string().trim().min(1).max(64),
  email: z.preprocess(
    (v) => (typeof v === 'string' && v.trim() === '' ? undefined : v),
    z.string().email().optional(),
  ),
  password: z.string().min(8).max(128),
});

export const webAuthRoutes: FastifyPluginAsync<WebAuthRoutesOptions> = async (fastify, opts) => {
  const discoveryCache = new Map<string, { doc: OidcDiscoveryMetadata; expiresAt: number }>();

  async function fetchDiscoveryForIssuer(issuerUrl: string): Promise<OidcDiscoveryMetadata> {
    const normalized = normalizeIssuerUrl(issuerUrl);
    const now = Date.now();
    const cached = discoveryCache.get(normalized);
    if (cached && cached.expiresAt > now) {
      return cached.doc;
    }
    const doc = await discoverOidcMetadata(normalized);
    discoveryCache.set(normalized, { doc, expiresAt: now + DISCOVERY_CACHE_TTL_MS });
    return doc;
  }

  fastify.get('/api/v1/config', async (request) => {
    const settings = await getOrInitServerSettings(opts.prisma, opts.env);
    const host = request.headers.host;
    const proto =
      typeof request.headers['x-forwarded-proto'] === 'string'
        ? request.headers['x-forwarded-proto'].split(',')[0]!.trim()
        : request.protocol;
    const requestOrigin = host ? `${proto}://${host}` : undefined;
    return toPublicServerConfig(settings, opts.env, requestOrigin);
  });

  fastify.post('/api/v1/setup/bootstrap', async (request, reply) => {
    const parsed = bootstrapSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'Validation Error', details: parsed.error.flatten() });
    }

    const settings = await getOrInitServerSettings(opts.prisma, opts.env);
    const adminCount = await opts.prisma.user.count({ where: { isAdmin: true } });
    if (settings.setupCompleted || adminCount > 0) {
      return reply.code(403).send({
        error: 'Setup Locked',
        message: 'Initial server setup has already been completed. Sign in as an admin to edit settings.',
      });
    }

    const data = parsed.data;
    const normalizedUsername = data.adminUsername.toLowerCase();
    const existingUsername = await opts.prisma.user.findUnique({
      where: { username: normalizedUsername },
    });
    if (existingUsername) {
      return reply.code(409).send({ error: 'Conflict', message: 'Username is already taken.' });
    }

    const issuerUrl = data.authentikIssuerUrl ? normalizeIssuerUrl(data.authentikIssuerUrl) : null;
    let jwksUri = data.authentikJwksUri ?? null;
    const webClientId = data.authentikWebClientId || data.authentikAndroidClientId || null;

    if (data.oidcEnabled) {
      if (!issuerUrl || !data.authentikAndroidClientId) {
        return reply.code(400).send({
          error: 'Validation Error',
          message: 'Authentik Issuer URL and Client ID are required when OIDC is enabled.',
        });
      }
      if (!jwksUri) {
        try {
          const discovered = await fetchDiscoveryForIssuer(issuerUrl);
          jwksUri = discovered.jwksUri;
        } catch (err) {
          return reply.code(400).send({
            error: 'OIDC Discovery Failed',
            message:
              err instanceof Error
                ? `Could not auto-discover OIDC metadata at ${issuerUrl}: ${err.message}`
                : 'Could not reach Authentik OIDC discovery endpoint.',
          });
        }
      }
    }

    if (data.authMode === 'OIDC_ONLY' && !data.oidcEnabled) {
      return reply.code(400).send({
        error: 'Validation Error',
        message: 'Enable Authentik OIDC before selecting OIDC_ONLY mode.',
      });
    }

    const host = request.headers.host;
    const proto =
      typeof request.headers['x-forwarded-proto'] === 'string'
        ? request.headers['x-forwarded-proto'].split(',')[0]!.trim()
        : request.protocol;
    const fallbackOrigin = host ? `${proto}://${host}` : opts.env.PUBLIC_BASE_URL;
    const publicBaseUrl = normalizeBaseUrl(data.publicBaseUrl || fallbackOrigin);

    const passwordHash = hashPassword(data.adminPassword);

    const result = await opts.prisma.$transaction(async (tx) => {
      const adminUser = await tx.user.create({
        data: {
          username: normalizedUsername,
          displayName: data.adminDisplayName,
          email: data.adminEmail ?? null,
          passwordHash,
          isAdmin: true,
        },
      });

      const updatedSettings = await tx.serverSettings.update({
        where: { id: 'default' },
        data: {
          setupCompleted: true,
          serverName: data.serverName,
          publicBaseUrl,
          authMode: data.authMode,
          oidcEnabled: data.oidcEnabled,
          authentikIssuerUrl: data.oidcEnabled ? issuerUrl : null,
          authentikJwksUri: data.oidcEnabled ? jwksUri : null,
          authentikAndroidClientId: data.oidcEnabled ? data.authentikAndroidClientId ?? null : null,
          authentikWebClientId: data.oidcEnabled ? webClientId : null,
          authentikWebClientSecret: data.oidcEnabled ? data.authentikWebClientSecret ?? null : null,
        },
      });

      return { adminUser, updatedSettings };
    });

    invalidateServerSettingsCache();
    const secret = result.updatedSettings.localJwtSecret!;
    const accessToken = await signLocalAccessToken(result.adminUser, secret);
    const refreshToken = await signLocalRefreshToken(result.adminUser.id, secret);

    return reply.code(201).send({
      accessToken,
      refreshToken,
      expiresIn: LOCAL_ACCESS_TTL_SECONDS,
      tokenType: 'Bearer',
      user: {
        id: result.adminUser.id,
        username: result.adminUser.username,
        displayName: result.adminUser.displayName,
        email: result.adminUser.email,
        isAdmin: result.adminUser.isAdmin,
      },
      config: toPublicServerConfig(result.updatedSettings, opts.env, publicBaseUrl),
    });
  });

  fastify.post('/api/v1/auth/local/login', async (request, reply) => {
    const parsed = localLoginSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'Validation Error', message: 'Enter username and password.' });
    }

    const settings = await getOrInitServerSettings(opts.prisma, opts.env);
    if (settings.authMode === 'OIDC_ONLY') {
      return reply.code(403).send({
        error: 'Local Sign-In Disabled',
        message: 'This server requires Authentik OIDC sign-in.',
      });
    }

    const username = parsed.data.username.toLowerCase();
    const user = await opts.prisma.user.findUnique({ where: { username } });
    if (!user || !verifyPassword(parsed.data.password, user.passwordHash)) {
      return reply.code(401).send({
        error: 'Unauthorized',
        message: 'Invalid username or password.',
      });
    }

    const secret = settings.localJwtSecret!;
    const accessToken = await signLocalAccessToken(user, secret);
    const refreshToken = await signLocalRefreshToken(user.id, secret);

    return {
      accessToken,
      refreshToken,
      expiresIn: LOCAL_ACCESS_TTL_SECONDS,
      tokenType: 'Bearer',
      user: {
        id: user.id,
        username: user.username,
        displayName: user.displayName,
        email: user.email,
        isAdmin: user.isAdmin,
      },
    };
  });

  fastify.post('/api/v1/auth/local/register', async (request, reply) => {
    const parsed = localRegisterSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'Validation Error', details: parsed.error.flatten() });
    }

    const settings = await getOrInitServerSettings(opts.prisma, opts.env);
    if (!settings.setupCompleted) {
      return reply.code(403).send({
        error: 'Setup Required',
        message: 'Complete initial server setup before registering accounts.',
      });
    }
    if (settings.authMode === 'OIDC_ONLY') {
      return reply.code(403).send({
        error: 'Local Registration Disabled',
        message: 'This server requires Authentik OIDC sign-in.',
      });
    }

    const username = parsed.data.username.toLowerCase();
    const existing = await opts.prisma.user.findUnique({ where: { username } });
    if (existing) {
      return reply.code(409).send({ error: 'Conflict', message: 'Username already taken.' });
    }

    const user = await opts.prisma.user.create({
      data: {
        username,
        displayName: parsed.data.displayName,
        email: parsed.data.email ?? null,
        passwordHash: hashPassword(parsed.data.password),
        isAdmin: false,
      },
    });

    const secret = settings.localJwtSecret!;
    const accessToken = await signLocalAccessToken(user, secret);
    const refreshToken = await signLocalRefreshToken(user.id, secret);

    return reply.code(201).send({
      accessToken,
      refreshToken,
      expiresIn: LOCAL_ACCESS_TTL_SECONDS,
      tokenType: 'Bearer',
      user: {
        id: user.id,
        username: user.username,
        displayName: user.displayName,
        email: user.email,
        isAdmin: user.isAdmin,
      },
    });
  });

  fastify.get('/api/v1/auth/oidc-config', async (request, reply) => {
    const settings = await getOrInitServerSettings(opts.prisma, opts.env);
    if (!settings.oidcEnabled || !settings.authentikIssuerUrl) {
      return reply.code(400).send({
        error: 'OIDC Disabled',
        message: 'Authentik OIDC is not enabled on this server.',
      });
    }
    const clientId = settings.authentikWebClientId || settings.authentikAndroidClientId;
    if (!clientId) {
      return reply.code(400).send({
        error: 'OIDC Misconfigured',
        message: 'No Authentik Client ID is configured on this server.',
      });
    }

    try {
      const discovery = await fetchDiscoveryForIssuer(settings.authentikIssuerUrl);
      return {
        issuer: discovery.issuer,
        authorizationEndpoint: discovery.authorizationEndpoint,
        endSessionEndpoint: discovery.endSessionEndpoint,
        clientId,
        scopes: 'openid profile email offline_access',
      };
    } catch (err) {
      request.log.error({ err }, 'Failed to fetch Authentik OIDC discovery document');
      return reply.code(502).send({
        error: 'Bad Gateway',
        message:
          err instanceof Error
            ? `Unable to reach Authentik OIDC discovery: ${err.message}`
            : 'Unable to reach Authentik OIDC discovery endpoint',
      });
    }
  });

  fastify.post('/api/v1/auth/token', async (request, reply) => {
    const parsed = tokenExchangeSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'Validation Error', details: parsed.error.flatten() });
    }

    const settings = await getOrInitServerSettings(opts.prisma, opts.env);
    const clientId = settings.authentikWebClientId || settings.authentikAndroidClientId;
    if (!settings.oidcEnabled || !settings.authentikIssuerUrl || !clientId) {
      return reply.code(400).send({
        error: 'OIDC Disabled',
        message: 'Authentik OIDC is not enabled on this server.',
      });
    }

    try {
      const discovery = await fetchDiscoveryForIssuer(settings.authentikIssuerUrl);
      const form = new URLSearchParams({
        grant_type: 'authorization_code',
        client_id: clientId,
        code: parsed.data.code,
        code_verifier: parsed.data.codeVerifier,
        redirect_uri: parsed.data.redirectUri,
      });
      if (settings.authentikWebClientSecret) {
        form.set('client_secret', settings.authentikWebClientSecret);
      }

      const tokenRes = await fetch(discovery.tokenEndpoint, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/x-www-form-urlencoded',
          Accept: 'application/json',
        },
        body: form.toString(),
        signal: AbortSignal.timeout(10_000),
      });

      const payload = (await tokenRes.json().catch(() => ({}))) as Record<string, unknown>;
      if (!tokenRes.ok || typeof payload.access_token !== 'string') {
        request.log.warn({ status: tokenRes.status, payload }, 'Authentik token exchange rejected');
        return reply.code(tokenRes.status >= 400 && tokenRes.status < 500 ? 401 : 502).send({
          error: 'Token Exchange Failed',
          message:
            typeof payload.error_description === 'string'
              ? payload.error_description
              : typeof payload.error === 'string'
                ? payload.error
                : `Token endpoint returned HTTP ${tokenRes.status}`,
        });
      }

      return {
        accessToken: payload.access_token,
        refreshToken: typeof payload.refresh_token === 'string' ? payload.refresh_token : null,
        idToken: typeof payload.id_token === 'string' ? payload.id_token : null,
        expiresIn: typeof payload.expires_in === 'number' ? payload.expires_in : 3600,
        tokenType: typeof payload.token_type === 'string' ? payload.token_type : 'Bearer',
      };
    } catch (err) {
      request.log.error({ err }, 'Authentik token exchange error');
      return reply.code(502).send({
        error: 'Bad Gateway',
        message: err instanceof Error ? err.message : 'Unable to reach Authentik token endpoint',
      });
    }
  });

  fastify.post('/api/v1/auth/refresh', async (request, reply) => {
    const parsed = refreshTokenSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'Validation Error', details: parsed.error.flatten() });
    }

    const settings = await getOrInitServerSettings(opts.prisma, opts.env);

    // Check if refresh token is a local GuildGain JWT
    let maybeLocal = false;
    try {
      const decoded = decodeJwt(parsed.data.refreshToken);
      maybeLocal = decoded.iss === LOCAL_JWT_ISSUER;
    } catch {
      maybeLocal = false;
    }

    if (maybeLocal) {
      try {
        const payload = await verifyLocalToken(
          parsed.data.refreshToken,
          settings.localJwtSecret!,
          'local_refresh',
        );
        const userId = typeof payload.sub === 'string' ? payload.sub : '';
        const user = userId ? await opts.prisma.user.findUnique({ where: { id: userId } }) : null;
        if (!user) {
          return reply.code(401).send({ error: 'Refresh Failed', message: 'User not found' });
        }
        const secret = settings.localJwtSecret!;
        return {
          accessToken: await signLocalAccessToken(user, secret),
          refreshToken: await signLocalRefreshToken(user.id, secret),
          idToken: null,
          expiresIn: LOCAL_ACCESS_TTL_SECONDS,
          tokenType: 'Bearer',
        };
      } catch {
        return reply.code(401).send({
          error: 'Refresh Failed',
          message: 'Refresh token is invalid or expired',
        });
      }
    }

    const clientId = settings.authentikWebClientId || settings.authentikAndroidClientId;
    if (!settings.oidcEnabled || !settings.authentikIssuerUrl || !clientId) {
      return reply.code(401).send({
        error: 'Refresh Failed',
        message: 'OIDC refresh is not configured on this server',
      });
    }

    try {
      const discovery = await fetchDiscoveryForIssuer(settings.authentikIssuerUrl);
      const form = new URLSearchParams({
        grant_type: 'refresh_token',
        client_id: clientId,
        refresh_token: parsed.data.refreshToken,
      });
      if (settings.authentikWebClientSecret) {
        form.set('client_secret', settings.authentikWebClientSecret);
      }

      const tokenRes = await fetch(discovery.tokenEndpoint, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/x-www-form-urlencoded',
          Accept: 'application/json',
        },
        body: form.toString(),
        signal: AbortSignal.timeout(10_000),
      });

      const payload = (await tokenRes.json().catch(() => ({}))) as Record<string, unknown>;
      if (!tokenRes.ok || typeof payload.access_token !== 'string') {
        return reply.code(401).send({
          error: 'Refresh Failed',
          message:
            typeof payload.error_description === 'string'
              ? payload.error_description
              : 'Refresh token is invalid or expired',
        });
      }

      return {
        accessToken: payload.access_token,
        refreshToken:
          typeof payload.refresh_token === 'string'
            ? payload.refresh_token
            : parsed.data.refreshToken,
        idToken: typeof payload.id_token === 'string' ? payload.id_token : null,
        expiresIn: typeof payload.expires_in === 'number' ? payload.expires_in : 3600,
        tokenType: typeof payload.token_type === 'string' ? payload.token_type : 'Bearer',
      };
    } catch (err) {
      request.log.error({ err }, 'Authentik token refresh error');
      return reply.code(502).send({
        error: 'Bad Gateway',
        message: err instanceof Error ? err.message : 'Unable to reach Authentik token endpoint',
      });
    }
  });
};
