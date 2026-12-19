import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Check, Copy, Download, Moon, Sun } from 'lucide-react';
import { useAuth } from '../lib/auth';
import { GuildGainMark } from '../components/Layout';

interface LoginPageProps {
  theme: 'dark' | 'light';
  onToggleTheme: () => void;
  returnTo?: string;
}

interface HealthState {
  status: 'checking' | 'ok' | 'degraded' | 'unreachable';
  db?: string;
  redis?: string;
}

export const LoginPage: React.FC<LoginPageProps> = ({ theme, onToggleTheme, returnTo = '/' }) => {
  const navigate = useNavigate();
  const { config, startLogin, loginLocal, registerLocal } = useAuth();
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [copiedUrl, setCopiedUrl] = useState(false);
  const [health, setHealth] = useState<HealthState>({ status: 'checking' });

  const [mode, setMode] = useState<'signin' | 'register'>('signin');
  const [username, setUsername] = useState('');
  const [displayName, setDisplayName] = useState('');
  const [password, setPassword] = useState('');

  useEffect(() => {
    if (config?.setupRequired) {
      navigate('/setup', { replace: true });
    }
  }, [config, navigate]);

  const apkUrl = config?.apkDownloadUrl || 'https://github.com/NoahSKipp/GuildGain/releases/latest';
  const serverDisplayName = config?.serverName || 'GuildGain';
  const issuerHost = (() => {
    if (!config?.oidcEnabled || !config.authentikIssuerUrl) return 'Local auth';
    try {
      return new URL(config.authentikIssuerUrl).host;
    } catch {
      return config.authentikIssuerUrl;
    }
  })();

  useEffect(() => {
    let active = true;
    fetch('/health', { headers: { Accept: 'application/json' } })
      .then(async (res) => {
        const data = (await res.json().catch(() => ({}))) as {
          status?: string;
          db?: string;
          redis?: string;
        };
        if (!active) return;
        if (res.ok && data.status === 'ok') {
          setHealth({ status: 'ok', db: data.db ?? 'ok', redis: data.redis ?? 'ok' });
        } else {
          setHealth({ status: 'degraded', db: data.db, redis: data.redis });
        }
      })
      .catch(() => {
        if (active) setHealth({ status: 'unreachable' });
      });
    return () => {
      active = false;
    };
  }, []);

  async function handleOidcLogin() {
    setError(null);
    setLoading(true);
    try {
      await startLogin(returnTo);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to start Authentik sign-in.');
      setLoading(false);
    }
  }

  async function handleLocalSubmit(e: React.FormEvent) {
    e.preventDefault();
    setError(null);
    if (!username.trim() || !password) {
      setError('Enter your username and password.');
      return;
    }
    setLoading(true);
    try {
      if (mode === 'register') {
        await registerLocal(username.trim(), displayName.trim() || username.trim(), password);
      } else {
        await loginLocal(username.trim(), password);
      }
      navigate(returnTo, { replace: true });
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Sign-in failed.');
      setLoading(false);
    }
  }

  function handleCopyServerUrl() {
    navigator.clipboard?.writeText(window.location.origin).catch(() => {});
    setCopiedUrl(true);
    setTimeout(() => setCopiedUrl(false), 1800);
  }

  const healthDotColor =
    health.status === 'ok'
      ? 'bg-teal'
      : health.status === 'checking'
        ? 'bg-ink-muted'
        : 'bg-error';

  const healthLabel =
    health.status === 'ok'
      ? `API online · DB ${health.db} · Redis ${health.redis}`
      : health.status === 'checking'
        ? 'Checking server status…'
        : health.status === 'degraded'
          ? 'API degraded · check database or Redis'
          : 'API unreachable';

  const showOidc = Boolean(config?.oidcEnabled);
  const showLocal = config ? config.localAuthEnabled : true;

  return (
    <div className="min-h-screen grid grid-cols-1 lg:grid-cols-[40%_60%] bg-canvas text-ink">
      {/* Left 40%: Editorial Brand & Real Server Status */}
      <aside className="bg-surface border-b lg:border-b-0 lg:border-r border-hairline flex flex-col justify-between px-7 py-8 sm:px-10 lg:px-12 lg:py-10">
        <div className="flex items-center gap-2.5">
          <div className="w-8 h-8 rounded-md bg-subtle border border-hairline flex items-center justify-center text-ink">
            <GuildGainMark size={18} />
          </div>
          <span className="text-base font-semibold tracking-tight">{serverDisplayName}</span>
        </div>

        <div className="py-10 lg:py-0 max-w-sm space-y-6">
          <div className="space-y-3">
            <p className="text-xs font-medium uppercase tracking-[0.08em] text-ink-muted">
              Self-hosted fitness utility
            </p>
            <h1 className="text-2xl sm:text-3xl font-semibold tracking-tight text-ink leading-tight">
              GuildGain tracks guild challenges, workout logs, and standings on your server.
            </h1>
            <p className="text-sm text-ink-secondary leading-relaxed">
              Sign in to sync Google Health Connect data from Android or record progressive challenges directly from the browser.
            </p>
          </div>

          <dl className="divide-y divide-hairline border-y border-hairline text-xs">
            <div className="py-2.5 flex items-center justify-between gap-4">
              <dt className="text-ink-secondary">Identity</dt>
              <dd className="tabular-mono text-ink font-medium">
                {showOidc && showLocal ? 'OIDC + Local' : showOidc ? 'Authentik OIDC' : 'Local accounts'}
              </dd>
            </div>
            <div className="py-2.5 flex items-center justify-between gap-4">
              <dt className="text-ink-secondary">Mobile sync</dt>
              <dd className="tabular-mono text-ink font-medium">Health Connect</dd>
            </div>
            <div className="py-2.5 flex items-center justify-between gap-4">
              <dt className="text-ink-secondary">Android connect</dt>
              <dd className="tabular-mono text-ink font-medium">Single Server URL</dd>
            </div>
          </dl>
        </div>

        <div className="pt-4 border-t border-hairline space-y-1.5" aria-live="polite">
          <div className="flex items-center gap-2 text-xs text-ink">
            <span className={`w-2 h-2 rounded-full shrink-0 ${healthDotColor}`} />
            <span className="tabular-mono">{healthLabel}</span>
          </div>
          <div className="text-xs text-ink-muted tabular-mono truncate">
            Identity: {issuerHost}
          </div>
        </div>
      </aside>

      {/* Right 60%: Borderless Auth Surface */}
      <main className="relative flex flex-col justify-between px-7 py-8 sm:px-12 lg:px-16 lg:py-10">
        <div className="flex justify-end">
          <button
            id="theme-toggle-btn"
            type="button"
            className="gg-btn-ghost gg-btn-sm"
            onClick={onToggleTheme}
            aria-label={theme === 'dark' ? 'Switch to light mode' : 'Switch to dark mode'}
          >
            {theme === 'dark' ? <Sun size={14} /> : <Moon size={14} />}
            <span>{theme === 'dark' ? 'Light' : 'Dark'}</span>
          </button>
        </div>

        <div className="w-full max-w-[400px] mx-auto py-12 lg:py-0 space-y-6">
          <div className="space-y-1.5">
            <h2 className="text-2xl font-semibold tracking-tight text-ink">
              {mode === 'register' && showLocal ? 'Create account' : 'Sign in'}
            </h2>
            <p className="text-sm text-ink-secondary">
              Connect to <span className="text-ink font-medium">{serverDisplayName}</span> to view standings and log workouts.
            </p>
          </div>

          {error && (
            <div className="gg-error-banner" role="alert">
              {error}
            </div>
          )}

          {showOidc && (
            <button
              id="authentik-signin-btn"
              type="button"
              className="gg-btn-primary w-full py-3"
              onClick={handleOidcLogin}
              disabled={loading}
            >
              {loading ? 'Redirecting to Authentik…' : 'Continue with Authentik'}
            </button>
          )}

          {showOidc && showLocal && (
            <div className="flex items-center gap-3 text-xs text-ink-muted">
              <div className="h-px flex-1 bg-hairline" />
              <span>or local account</span>
              <div className="h-px flex-1 bg-hairline" />
            </div>
          )}

          {showLocal && (
            <form className="space-y-3.5" onSubmit={handleLocalSubmit} noValidate>
              <div>
                <label className="gg-label" htmlFor="login-username">Username</label>
                <input
                  id="login-username"
                  className="gg-input tabular-mono"
                  value={username}
                  onChange={(e) => setUsername(e.target.value)}
                  autoComplete="username"
                  required
                />
              </div>
              {mode === 'register' && (
                <div>
                  <label className="gg-label" htmlFor="login-display">Display name</label>
                  <input
                    id="login-display"
                    className="gg-input"
                    value={displayName}
                    onChange={(e) => setDisplayName(e.target.value)}
                    required
                  />
                </div>
              )}
              <div>
                <label className="gg-label" htmlFor="login-password">Password</label>
                <input
                  id="login-password"
                  className="gg-input"
                  type="password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  autoComplete={mode === 'register' ? 'new-password' : 'current-password'}
                  required
                />
              </div>
              <button
                type="submit"
                className={showOidc ? 'gg-btn-secondary w-full py-2.5' : 'gg-btn-primary w-full py-3'}
                disabled={loading}
              >
                {loading
                  ? 'Signing in…'
                  : mode === 'register'
                    ? 'Create account'
                    : 'Sign in'}
              </button>
              <button
                type="button"
                className="w-full text-xs text-ink-secondary hover:text-ink py-1"
                onClick={() => {
                  setError(null);
                  setMode((m) => (m === 'signin' ? 'register' : 'signin'));
                }}
              >
                {mode === 'register'
                  ? 'Already have an account? Sign in'
                  : 'New here? Create a local account'}
              </button>
            </form>
          )}

          <div className="pt-4 border-t border-hairline space-y-3">
            <a
              id="download-apk-link"
              href={apkUrl}
              target="_blank"
              rel="noreferrer"
              className="gg-btn-secondary w-full py-2.5"
            >
              <Download size={15} />
              <span>Download Android APK</span>
            </a>

            <div className="space-y-1.5">
              <div className="text-xs text-ink-muted">
                In the Android app, enter only this Server URL:
              </div>
              <div className="flex items-center gap-2">
                <div className="tabular-mono text-xs text-ink flex-1 min-w-0 truncate bg-surface border border-hairline rounded-md px-3 py-2">
                  {window.location.origin}
                </div>
                <button
                  type="button"
                  className="gg-btn-secondary gg-btn-sm py-2 px-2.5 shrink-0"
                  onClick={handleCopyServerUrl}
                  aria-label="Copy server URL"
                >
                  {copiedUrl ? <Check size={14} className="text-teal" /> : <Copy size={14} />}
                </button>
              </div>
            </div>
          </div>
        </div>

        <div className="text-xs text-ink-muted tabular-mono text-center lg:text-left">
          {window.location.origin}
        </div>
      </main>
    </div>
  );
};
