import crypto from 'node:crypto';
import type { PrismaClient, ServerSettings } from '@prisma/client';
import { jwtVerify, SignJWT, type JWTPayload } from 'jose';
import type { AppEnv } from '../config/env.js';

export const LOCAL_JWT_ISSUER = 'guildgain:local';
export const LOCAL_JWT_AUDIENCE = 'guildgain-api';
export const LOCAL_ACCESS_TTL_SECONDS = 60 * 60 * 24 * 30; // 30 days
export const LOCAL_REFRESH_TTL_SECONDS = 60 * 60 * 24 * 90; // 90 days
export const ANDROID_REDIRECT_URI = 'com.guildgain.auth://callback';
export const DEFAULT_APK_DOWNLOAD_URL = 'https://github.com/NoahSKipp/GuildGain/releases/latest';

export interface OidcDiscoveryMetadata {
  issuer: string;
  authorizationEndpoint: string;
  tokenEndpoint: string;
  jwksUri: string;
  endSessionEndpoint: string | null;
}

export interface PublicServerConfig {
  appName: string;
  serverName: string;
  setupRequired: boolean;
  authMode: 'LOCAL_AND_OIDC' | 'OIDC_ONLY' | 'LOCAL_ONLY';
  oidcEnabled: boolean;
  localAuthEnabled: boolean;
  publicBaseUrl: string;
  authentikIssuerUrl: string | null;
  authentikClientId: string | null;
  authentikAndroidClientId: string | null;
  webRedirectUri: string;
  androidRedirectUri: string;
  apkDownloadUrl: string;
}

const SETTINGS_CACHE_TTL_MS = 30_000;
let cachedSettings: { value: ServerSettings; expiresAt: number } | null = null;

export function invalidateServerSettingsCache(): void {
  cachedSettings = null;
}

export function normalizeBaseUrl(raw: string): string {
  return raw.trim().replace(/\/+$/, '');
}

export function normalizeIssuerUrl(raw: string): string {
  const trimmed = raw.trim();
  return trimmed.endsWith('/') ? trimmed : `${trimmed}/`;
}

export function hashPassword(password: string): string {
  const salt = crypto.randomBytes(16).toString('hex');
  const derived = crypto.scryptSync(password, salt, 64).toString('hex');
  return `scrypt$${salt}$${derived}`;
}

export function verifyPassword(password: string, storedHash: string | null | undefined): boolean {
  if (!storedHash) return false;
  const parts = storedHash.split('$');
  if (parts.length !== 3 || parts[0] !== 'scrypt') return false;
  const [, saltHex, hashHex] = parts;
  if (!saltHex || !hashHex) return false;
  try {
    const derived = crypto.scryptSync(password, saltHex, 64);
    const expected = Buffer.from(hashHex, 'hex');
    if (derived.length !== expected.length) return false;
    return crypto.timingSafeEqual(derived, expected);
  } catch {
    return false;
  }
}

export async function signLocalAccessToken(
  user: { id: string; username: string; isAdmin: boolean },
  secret: string,
): Promise<string> {
  const key = new TextEncoder().encode(secret);
  return new SignJWT({
    typ: 'local_access',
    preferred_username: user.username,
    is_admin: user.isAdmin,
  })
    .setProtectedHeader({ alg: 'HS256' })
    .setIssuer(LOCAL_JWT_ISSUER)
    .setAudience(LOCAL_JWT_AUDIENCE)
    .setSubject(user.id)
    .setIssuedAt()
    .setExpirationTime(`${LOCAL_ACCESS_TTL_SECONDS}s`)
    .sign(key);
}

export async function signLocalRefreshToken(userId: string, secret: string): Promise<string> {
  const key = new TextEncoder().encode(secret);
  return new SignJWT({ typ: 'local_refresh' })
    .setProtectedHeader({ alg: 'HS256' })
    .setIssuer(LOCAL_JWT_ISSUER)
    .setAudience(LOCAL_JWT_AUDIENCE)
    .setSubject(userId)
    .setIssuedAt()
    .setExpirationTime(`${LOCAL_REFRESH_TTL_SECONDS}s`)
    .sign(key);
}

export async function verifyLocalToken(
  token: string,
  secret: string,
  expectedType: 'local_access' | 'local_refresh' = 'local_access',
): Promise<JWTPayload> {
  const key = new TextEncoder().encode(secret);
  const { payload } = await jwtVerify(token, key, {
    issuer: LOCAL_JWT_ISSUER,
    audience: LOCAL_JWT_AUDIENCE,
    algorithms: ['HS256'],
  });
  if (payload.typ !== expectedType) {
    throw new Error(`Invalid local token type: expected ${expectedType}`);
  }
  return payload;
}

export async function discoverOidcMetadata(issuerUrl: string): Promise<OidcDiscoveryMetadata> {
  const normalized = normalizeIssuerUrl(issuerUrl);
  const url = `${normalized}.well-known/openid-configuration`;
  const res = await fetch(url, {
    headers: { Accept: 'application/json' },
    signal: AbortSignal.timeout(10_000),
  });
  if (!res.ok) {
    throw new Error(`OIDC discovery at ${url} returned HTTP ${res.status}`);
  }
  const doc = (await res.json()) as Partial<{
    issuer: string;
    authorization_endpoint: string;
    token_endpoint: string;
    jwks_uri: string;
    end_session_endpoint: string;
  }>;
  if (!doc.authorization_endpoint || !doc.token_endpoint || !doc.jwks_uri) {
    throw new Error(
      'OIDC discovery document missing authorization_endpoint, token_endpoint, or jwks_uri',
    );
  }
  return {
    issuer: doc.issuer || normalized,
    authorizationEndpoint: doc.authorization_endpoint,
    tokenEndpoint: doc.token_endpoint,
    jwksUri: doc.jwks_uri,
    endSessionEndpoint: doc.end_session_endpoint ?? null,
  };
}

export async function getOrInitServerSettings(
  prisma: PrismaClient,
  env: AppEnv,
): Promise<ServerSettings> {
  const now = Date.now();
  if (cachedSettings && cachedSettings.expiresAt > now) {
    return cachedSettings.value;
  }

  let settings = await prisma.serverSettings.findUnique({ where: { id: 'default' } });

  if (!settings) {
    const hasEnvOidc = Boolean(env.AUTHENTIK_ISSUER_URL && env.AUTHENTIK_CLIENT_ID);
    const localSecret = env.JWT_SECRET || crypto.randomBytes(32).toString('hex');
    const derivedJwks =
      env.AUTHENTIK_JWKS_URI ||
      (env.AUTHENTIK_ISSUER_URL
        ? `${normalizeIssuerUrl(env.AUTHENTIK_ISSUER_URL)}jwks/`
        : null);

    settings = await prisma.serverSettings.upsert({
      where: { id: 'default' },
      update: {},
      create: {
        id: 'default',
        setupCompleted: hasEnvOidc,
        serverName: 'GuildGain',
        publicBaseUrl: normalizeBaseUrl(env.PUBLIC_BASE_URL),
        authMode: 'LOCAL_AND_OIDC',
        oidcEnabled: hasEnvOidc,
        authentikIssuerUrl: env.AUTHENTIK_ISSUER_URL ?? null,
        authentikJwksUri: hasEnvOidc ? derivedJwks : null,
        authentikAndroidClientId: env.AUTHENTIK_CLIENT_ID ?? null,
        authentikWebClientId: env.AUTHENTIK_WEB_CLIENT_ID ?? env.AUTHENTIK_CLIENT_ID ?? null,
        authentikWebClientSecret: env.AUTHENTIK_WEB_CLIENT_SECRET ?? null,
        localJwtSecret: localSecret,
        apkDownloadUrl: DEFAULT_APK_DOWNLOAD_URL,
      },
    });
  } else if (!settings.localJwtSecret) {
    const localSecret = env.JWT_SECRET || crypto.randomBytes(32).toString('hex');
    settings = await prisma.serverSettings.update({
      where: { id: 'default' },
      data: { localJwtSecret: localSecret },
    });
  }

  cachedSettings = { value: settings, expiresAt: now + SETTINGS_CACHE_TTL_MS };
  return settings;
}

export function toPublicServerConfig(
  settings: ServerSettings,
  env: AppEnv,
  requestOrigin?: string,
): PublicServerConfig {
  const configuredBase = settings.publicBaseUrl ? normalizeBaseUrl(settings.publicBaseUrl) : '';
  const envBase = normalizeBaseUrl(env.PUBLIC_BASE_URL);
  const isDefaultLocal = (url: string) =>
    !url || url === 'http://127.0.0.1:8080' || url === 'http://localhost:8080';

  const publicBaseUrl =
    !isDefaultLocal(configuredBase)
      ? configuredBase
      : requestOrigin && !isDefaultLocal(normalizeBaseUrl(requestOrigin))
        ? normalizeBaseUrl(requestOrigin)
        : configuredBase || envBase;

  const webClientId = settings.authentikWebClientId || settings.authentikAndroidClientId || null;

  return {
    appName: 'GuildGain',
    serverName: settings.serverName || 'GuildGain',
    setupRequired: !settings.setupCompleted,
    authMode: settings.authMode,
    oidcEnabled: Boolean(
      settings.oidcEnabled && settings.authentikIssuerUrl && settings.authentikJwksUri,
    ),
    localAuthEnabled: settings.authMode !== 'OIDC_ONLY',
    publicBaseUrl,
    authentikIssuerUrl: settings.oidcEnabled ? settings.authentikIssuerUrl : null,
    authentikClientId: settings.oidcEnabled ? webClientId : null,
    authentikAndroidClientId: settings.oidcEnabled ? settings.authentikAndroidClientId : null,
    webRedirectUri: `${publicBaseUrl}/auth/callback`,
    androidRedirectUri: ANDROID_REDIRECT_URI,
    apkDownloadUrl: settings.apkDownloadUrl || DEFAULT_APK_DOWNLOAD_URL,
  };
}
