import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { generatePkcePair } from './pkce';

const STORAGE_KEY_TOKENS = 'guildgain_tokens_v1';
const STORAGE_KEY_PKCE = 'guildgain_pkce_v1';

interface StoredTokens {
  accessToken: string;
  refreshToken: string | null;
  expiresAt: number;
}

interface StoredPkce {
  codeVerifier: string;
  state: string;
  redirectUri: string;
  returnTo: string;
}

export interface ServerConfig {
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

export interface BootstrapPayload {
  serverName: string;
  publicBaseUrl?: string;
  adminUsername: string;
  adminDisplayName: string;
  adminEmail?: string;
  adminPassword: string;
  authMode: 'LOCAL_AND_OIDC' | 'OIDC_ONLY' | 'LOCAL_ONLY';
  oidcEnabled: boolean;
  authentikIssuerUrl?: string;
  authentikJwksUri?: string;
  authentikAndroidClientId?: string;
  authentikWebClientId?: string;
  authentikWebClientSecret?: string;
}

interface AuthContextValue {
  accessToken: string | null;
  isAuthenticated: boolean;
  isReady: boolean;
  config: ServerConfig | null;
  reloadConfig: () => Promise<ServerConfig | null>;
  startLogin: (returnTo?: string) => Promise<void>;
  loginLocal: (username: string, password: string) => Promise<void>;
  registerLocal: (username: string, displayName: string, password: string, email?: string) => Promise<void>;
  completeSetupBootstrap: (payload: BootstrapPayload) => Promise<void>;
  completeCallback: (code: string, state: string | null) => Promise<string>;
  refreshTokens: () => Promise<string | null>;
  signOut: () => void;
}

const AuthContext = createContext<AuthContextValue | null>(null);

function loadTokens(): StoredTokens | null {
  try {
    const raw = localStorage.getItem(STORAGE_KEY_TOKENS);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as StoredTokens;
    return parsed?.accessToken ? parsed : null;
  } catch {
    return null;
  }
}

function saveTokens(tokens: StoredTokens | null): void {
  if (!tokens) {
    localStorage.removeItem(STORAGE_KEY_TOKENS);
  } else {
    localStorage.setItem(STORAGE_KEY_TOKENS, JSON.stringify(tokens));
  }
}

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [tokens, setTokens] = useState<StoredTokens | null>(() => loadTokens());
  const [config, setConfig] = useState<ServerConfig | null>(null);
  const [isReady, setIsReady] = useState(false);

  const reloadConfig = useCallback(async (): Promise<ServerConfig | null> => {
    try {
      const res = await fetch('/api/v1/config');
      if (!res.ok) return null;
      const data = (await res.json()) as ServerConfig;
      setConfig(data);
      return data;
    } catch {
      return null;
    }
  }, []);

  useEffect(() => {
    void reloadConfig().finally(() => setIsReady(true));
  }, [reloadConfig]);

  const applyTokenPayload = useCallback(
    (data: { accessToken: string; refreshToken?: string | null; expiresIn?: number }) => {
      const next: StoredTokens = {
        accessToken: data.accessToken,
        refreshToken: data.refreshToken ?? null,
        expiresAt: Date.now() + ((data.expiresIn ?? 3600) - 30) * 1000,
      };
      saveTokens(next);
      setTokens(next);
    },
    [],
  );

  const refreshTokens = useCallback(async (): Promise<string | null> => {
    const current = loadTokens();
    if (!current?.refreshToken) return null;
    try {
      const res = await fetch('/api/v1/auth/refresh', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ refreshToken: current.refreshToken }),
      });
      if (!res.ok) {
        saveTokens(null);
        setTokens(null);
        return null;
      }
      const data = (await res.json()) as {
        accessToken: string;
        refreshToken: string | null;
        expiresIn: number;
      };
      applyTokenPayload({
        accessToken: data.accessToken,
        refreshToken: data.refreshToken ?? current.refreshToken,
        expiresIn: data.expiresIn,
      });
      return data.accessToken;
    } catch {
      return null;
    }
  }, [applyTokenPayload]);

  const startLogin = useCallback(async (returnTo = '/') => {
    const res = await fetch('/api/v1/auth/oidc-config');
    if (!res.ok) {
      const err = (await res.json().catch(() => ({}))) as { message?: string };
      throw new Error(err.message || 'Unable to load Authentik OIDC configuration');
    }
    const oidc = (await res.json()) as {
      authorizationEndpoint: string;
      clientId: string;
      scopes: string;
    };

    const { codeVerifier, codeChallenge, state } = await generatePkcePair();
    const redirectUri = `${window.location.origin}/auth/callback`;
    const pkceRecord: StoredPkce = { codeVerifier, state, redirectUri, returnTo };
    sessionStorage.setItem(STORAGE_KEY_PKCE, JSON.stringify(pkceRecord));

    const url = new URL(oidc.authorizationEndpoint);
    url.searchParams.set('client_id', oidc.clientId);
    url.searchParams.set('response_type', 'code');
    url.searchParams.set('redirect_uri', redirectUri);
    url.searchParams.set('scope', oidc.scopes);
    url.searchParams.set('state', state);
    url.searchParams.set('code_challenge', codeChallenge);
    url.searchParams.set('code_challenge_method', 'S256');
    window.location.assign(url.toString());
  }, []);

  const loginLocal = useCallback(
    async (username: string, password: string) => {
      const res = await fetch('/api/v1/auth/local/login', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ username, password }),
      });
      const data = (await res.json().catch(() => ({}))) as {
        accessToken?: string;
        refreshToken?: string | null;
        expiresIn?: number;
        message?: string;
      };
      if (!res.ok || !data.accessToken) {
        throw new Error(data.message || 'Invalid username or password.');
      }
      applyTokenPayload({
        accessToken: data.accessToken,
        refreshToken: data.refreshToken,
        expiresIn: data.expiresIn,
      });
    },
    [applyTokenPayload],
  );

  const registerLocal = useCallback(
    async (username: string, displayName: string, password: string, email?: string) => {
      const res = await fetch('/api/v1/auth/local/register', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ username, displayName, password, email: email || undefined }),
      });
      const data = (await res.json().catch(() => ({}))) as {
        accessToken?: string;
        refreshToken?: string | null;
        expiresIn?: number;
        message?: string;
      };
      if (!res.ok || !data.accessToken) {
        throw new Error(data.message || 'Unable to create account.');
      }
      applyTokenPayload({
        accessToken: data.accessToken,
        refreshToken: data.refreshToken,
        expiresIn: data.expiresIn,
      });
    },
    [applyTokenPayload],
  );

  const completeSetupBootstrap = useCallback(
    async (payload: BootstrapPayload) => {
      const res = await fetch('/api/v1/setup/bootstrap', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
      });
      const data = (await res.json().catch(() => ({}))) as {
        accessToken?: string;
        refreshToken?: string | null;
        expiresIn?: number;
        config?: ServerConfig;
        message?: string;
      };
      if (!res.ok || !data.accessToken) {
        throw new Error(data.message || 'Setup failed. Check your fields and try again.');
      }
      if (data.config) setConfig(data.config);
      applyTokenPayload({
        accessToken: data.accessToken,
        refreshToken: data.refreshToken,
        expiresIn: data.expiresIn,
      });
    },
    [applyTokenPayload],
  );

  const completeCallback = useCallback(
    async (code: string, state: string | null) => {
      const raw = sessionStorage.getItem(STORAGE_KEY_PKCE);
      sessionStorage.removeItem(STORAGE_KEY_PKCE);
      if (!raw) throw new Error('Missing PKCE session state. Please try signing in again.');
      const pkce = JSON.parse(raw) as StoredPkce;
      if (!state || state !== pkce.state) {
        throw new Error('OIDC state mismatch. Please restart sign-in.');
      }

      const res = await fetch('/api/v1/auth/token', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          code,
          codeVerifier: pkce.codeVerifier,
          redirectUri: pkce.redirectUri,
        }),
      });
      const data = (await res.json().catch(() => ({}))) as {
        accessToken?: string;
        refreshToken?: string | null;
        expiresIn?: number;
        message?: string;
      };
      if (!res.ok || !data.accessToken) {
        throw new Error(data.message || 'Token exchange failed');
      }

      applyTokenPayload({
        accessToken: data.accessToken,
        refreshToken: data.refreshToken,
        expiresIn: data.expiresIn,
      });
      return pkce.returnTo || '/';
    },
    [applyTokenPayload],
  );

  const signOut = useCallback(() => {
    saveTokens(null);
    sessionStorage.removeItem(STORAGE_KEY_PKCE);
    setTokens(null);
  }, []);

  useEffect(() => {
    if (tokens && tokens.expiresAt <= Date.now() && tokens.refreshToken) {
      void refreshTokens();
    }
  }, [tokens, refreshTokens]);

  return (
    <AuthContext.Provider
      value={{
        accessToken: tokens?.accessToken ?? null,
        isAuthenticated: Boolean(tokens?.accessToken),
        isReady,
        config,
        reloadConfig,
        startLogin,
        loginLocal,
        registerLocal,
        completeSetupBootstrap,
        completeCallback,
        refreshTokens,
        signOut,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
};

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
