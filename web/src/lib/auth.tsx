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
  publicBaseUrl: string;
  authentikIssuerUrl: string;
  authentikClientId: string;
  webRedirectUri: string;
  apkDownloadUrl: string;
}

interface AuthContextValue {
  accessToken: string | null;
  isAuthenticated: boolean;
  isReady: boolean;
  config: ServerConfig | null;
  startLogin: (returnTo?: string) => Promise<void>;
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

  useEffect(() => {
    fetch('/api/v1/config')
      .then((res) => (res.ok ? res.json() : null))
      .then((data: ServerConfig | null) => {
        if (data) setConfig(data);
      })
      .catch(() => {})
      .finally(() => setIsReady(true));
  }, []);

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
      const next: StoredTokens = {
        accessToken: data.accessToken,
        refreshToken: data.refreshToken ?? current.refreshToken,
        expiresAt: Date.now() + (data.expiresIn - 30) * 1000,
      };
      saveTokens(next);
      setTokens(next);
      return next.accessToken;
    } catch {
      return null;
    }
  }, []);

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

  const completeCallback = useCallback(async (code: string, state: string | null) => {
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

    const next: StoredTokens = {
      accessToken: data.accessToken,
      refreshToken: data.refreshToken ?? null,
      expiresAt: Date.now() + ((data.expiresIn ?? 3600) - 30) * 1000,
    };
    saveTokens(next);
    setTokens(next);
    return pkce.returnTo || '/';
  }, []);

  const signOut = useCallback(() => {
    saveTokens(null);
    sessionStorage.removeItem(STORAGE_KEY_PKCE);
    setTokens(null);
  }, []);

  // Auto-refresh expired token on mount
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
        startLogin,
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
