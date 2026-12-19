import type { FastifyPluginAsync } from 'fastify';
import { z } from 'zod';
import type { AppEnv } from '../config/env.js';

export interface WebAuthRoutesOptions {
  env: AppEnv;
}

interface OidcDiscoveryDoc {
  issuer: string;
  authorization_endpoint: string;
  token_endpoint: string;
  end_session_endpoint?: string;
}

const DISCOVERY_CACHE_TTL_MS = 5 * 60_000;
const APK_RELEASE_URL = 'https://github.com/NoahSKipp/GuildGain/releases/latest';

const tokenExchangeSchema = z.object({
  code: z.string().min(1),
  codeVerifier: z.string().min(1),
  redirectUri: z.string().url(),
});

const refreshTokenSchema = z.object({
  refreshToken: z.string().min(1),
});

function normalizeBaseUrl(raw: string): string {
  return raw.trim().replace(/\/+$/, '');
}

function discoveryUrlForIssuer(issuerUrl: string): string {
  const withSlash = issuerUrl.endsWith('/') ? issuerUrl : `${issuerUrl}/`;
  return `${withSlash}.well-known/openid-configuration`;
}

export const webAuthRoutes: FastifyPluginAsync<WebAuthRoutesOptions> = async (fastify, opts) => {
  let cachedDiscovery: { doc: OidcDiscoveryDoc; expiresAt: number } | null = null;

  async function fetchDiscovery(): Promise<OidcDiscoveryDoc> {
    const now = Date.now();
    if (cachedDiscovery && cachedDiscovery.expiresAt > now) {
      return cachedDiscovery.doc;
    }

    const url = discoveryUrlForIssuer(opts.env.AUTHENTIK_ISSUER_URL);
    const res = await fetch(url, {
      headers: { Accept: 'application/json' },
      signal: AbortSignal.timeout(10_000),
    });
    if (!res.ok) {
      throw new Error(`OIDC discovery at ${url} returned HTTP ${res.status}`);
    }

    const doc = (await res.json()) as Partial<OidcDiscoveryDoc>;
    if (!doc.authorization_endpoint || !doc.token_endpoint) {
      throw new Error('OIDC discovery document missing authorization_endpoint or token_endpoint');
    }

    const normalized: OidcDiscoveryDoc = {
      issuer: doc.issuer || opts.env.AUTHENTIK_ISSUER_URL,
      authorization_endpoint: doc.authorization_endpoint,
      token_endpoint: doc.token_endpoint,
      end_session_endpoint: doc.end_session_endpoint,
    };

    cachedDiscovery = { doc: normalized, expiresAt: now + DISCOVERY_CACHE_TTL_MS };
    return normalized;
  }

  fastify.get('/api/v1/config', async () => {
    const publicBaseUrl = normalizeBaseUrl(opts.env.PUBLIC_BASE_URL);
    return {
      appName: 'GuildGain',
      publicBaseUrl,
      authentikIssuerUrl: opts.env.AUTHENTIK_ISSUER_URL,
      authentikClientId: opts.env.AUTHENTIK_WEB_CLIENT_ID,
      webRedirectUri: `${publicBaseUrl}/auth/callback`,
      apkDownloadUrl: APK_RELEASE_URL,
    };
  });

  fastify.get('/api/v1/auth/oidc-config', async (request, reply) => {
    try {
      const discovery = await fetchDiscovery();
      return {
        issuer: discovery.issuer,
        authorizationEndpoint: discovery.authorization_endpoint,
        endSessionEndpoint: discovery.end_session_endpoint ?? null,
        clientId: opts.env.AUTHENTIK_WEB_CLIENT_ID,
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

    try {
      const discovery = await fetchDiscovery();
      const form = new URLSearchParams({
        grant_type: 'authorization_code',
        client_id: opts.env.AUTHENTIK_WEB_CLIENT_ID,
        code: parsed.data.code,
        code_verifier: parsed.data.codeVerifier,
        redirect_uri: parsed.data.redirectUri,
      });
      if (opts.env.AUTHENTIK_WEB_CLIENT_SECRET) {
        form.set('client_secret', opts.env.AUTHENTIK_WEB_CLIENT_SECRET);
      }

      const tokenRes = await fetch(discovery.token_endpoint, {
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

    try {
      const discovery = await fetchDiscovery();
      const form = new URLSearchParams({
        grant_type: 'refresh_token',
        client_id: opts.env.AUTHENTIK_WEB_CLIENT_ID,
        refresh_token: parsed.data.refreshToken,
      });
      if (opts.env.AUTHENTIK_WEB_CLIENT_SECRET) {
        form.set('client_secret', opts.env.AUTHENTIK_WEB_CLIENT_SECRET);
      }

      const tokenRes = await fetch(discovery.token_endpoint, {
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
