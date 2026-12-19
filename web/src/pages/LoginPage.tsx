import React, { useEffect, useState } from 'react';
import { Check, ChevronDown, ChevronUp, Copy, Download, Moon, Sun } from 'lucide-react';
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
  const { config, startLogin } = useAuth();
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);
  const [showDetails, setShowDetails] = useState(false);
  const [health, setHealth] = useState<HealthState>({ status: 'checking' });

  const callbackUrl = `${window.location.origin}/auth/callback`;
  const apkUrl = config?.apkDownloadUrl || 'https://github.com/NoahSKipp/GuildGain/releases/latest';
  const issuerHost = (() => {
    if (!config?.authentikIssuerUrl) return 'Pending configuration';
    try {
      return new URL(config.authentikIssuerUrl).host;
    } catch {
      return config.authentikIssuerUrl;
    }
  })();
  const isPlaceholderIssuer = Boolean(config?.authentikIssuerUrl?.includes('yourdomain.com'));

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

  async function handleLogin() {
    setError(null);
    setLoading(true);
    try {
      await startLogin(returnTo);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to start Authentik sign-in.');
      setLoading(false);
    }
  }

  function handleCopy() {
    navigator.clipboard?.writeText(callbackUrl).catch(() => {});
    setCopied(true);
    setTimeout(() => setCopied(false), 1800);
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

  return (
    <div className="min-h-screen grid grid-cols-1 lg:grid-cols-[40%_60%] bg-canvas text-ink">
      {/* Left 40%: Editorial Brand & Real Server Status */}
      <aside className="bg-surface border-b lg:border-b-0 lg:border-r border-hairline flex flex-col justify-between px-7 py-8 sm:px-10 lg:px-12 lg:py-10">
        <div className="flex items-center gap-2.5">
          <div className="w-8 h-8 rounded-md bg-subtle border border-hairline flex items-center justify-center text-ink">
            <GuildGainMark size={18} />
          </div>
          <span className="text-base font-semibold tracking-tight">GuildGain</span>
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
              Sign in with Authentik to sync Google Health Connect data from Android or record lifts directly from the browser.
            </p>
          </div>

          <dl className="divide-y divide-hairline border-y border-hairline text-xs">
            <div className="py-2.5 flex items-center justify-between gap-4">
              <dt className="text-ink-secondary">Identity</dt>
              <dd className="tabular-mono text-ink font-medium">Authentik OIDC PKCE</dd>
            </div>
            <div className="py-2.5 flex items-center justify-between gap-4">
              <dt className="text-ink-secondary">Mobile sync</dt>
              <dd className="tabular-mono text-ink font-medium">Health Connect</dd>
            </div>
            <div className="py-2.5 flex items-center justify-between gap-4">
              <dt className="text-ink-secondary">Scoring</dt>
              <dd className="tabular-mono text-ink font-medium">Deterministic XP</dd>
            </div>
          </dl>
        </div>

        <div className="pt-4 border-t border-hairline space-y-1.5" aria-live="polite">
          <div className="flex items-center gap-2 text-xs text-ink">
            <span className={`w-2 h-2 rounded-full shrink-0 ${healthDotColor}`} />
            <span className="tabular-mono">{healthLabel}</span>
          </div>
          <div className="text-xs text-ink-muted tabular-mono truncate">
            OIDC issuer: {issuerHost}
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

        <div className="w-full max-w-[400px] mx-auto py-12 lg:py-0 space-y-7">
          <div className="space-y-2">
            <h2 className="text-2xl font-semibold tracking-tight text-ink">Sign in</h2>
            <p className="text-sm text-ink-secondary">
              Authenticate via your homelab Authentik provider to access active competitions and guild standings.
            </p>
          </div>

          {isPlaceholderIssuer && (
            <div className="px-3.5 py-2.5 text-xs rounded-md border border-hairline bg-subtle text-ink-secondary">
              Placeholder OIDC issuer detected (<span className="tabular-mono text-ink">{issuerHost}</span>). Set <span className="tabular-mono text-ink">AUTHENTIK_ISSUER_URL</span> in your server environment before signing in.
            </div>
          )}

          {error && (
            <div className="gg-error-banner" role="alert">
              {error}
            </div>
          )}

          <div className="space-y-3">
            <button
              id="authentik-signin-btn"
              type="button"
              className="gg-btn-primary w-full py-3"
              onClick={handleLogin}
              disabled={loading}
            >
              {loading ? 'Redirecting to Authentik…' : 'Continue with Authentik'}
            </button>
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
          </div>

          <div className="pt-4 border-t border-hairline">
            <button
              id="server-details-toggle"
              type="button"
              className="w-full flex items-center justify-between text-xs font-medium text-ink-secondary hover:text-ink transition-colors duration-150 ease-out py-1"
              onClick={() => setShowDetails((prev) => !prev)}
              aria-expanded={showDetails}
              aria-controls="oidc-details-panel"
            >
              <span>OIDC provider details</span>
              {showDetails ? <ChevronUp size={14} /> : <ChevronDown size={14} />}
            </button>

            {showDetails && (
              <div id="oidc-details-panel" className="mt-3 space-y-3 text-xs">
                <div className="space-y-1">
                  <div className="text-ink-muted">Issuer URL</div>
                  <div className="tabular-mono text-ink break-all bg-surface border border-hairline rounded-md px-3 py-2">
                    {config?.authentikIssuerUrl || 'Loading…'}
                  </div>
                </div>
                <div className="space-y-1">
                  <div className="text-ink-muted">Client ID</div>
                  <div className="tabular-mono text-ink bg-surface border border-hairline rounded-md px-3 py-2">
                    {config?.authentikClientId || '—'}
                  </div>
                </div>
                <div className="space-y-1">
                  <div className="text-ink-muted">Web Redirect URI</div>
                  <div className="flex items-center gap-2">
                    <div className="tabular-mono text-ink flex-1 min-w-0 truncate bg-surface border border-hairline rounded-md px-3 py-2">
                      {callbackUrl}
                    </div>
                    <button
                      type="button"
                      className="gg-btn-secondary gg-btn-sm py-2 px-2.5 shrink-0"
                      onClick={handleCopy}
                      title="Copy redirect URI"
                      aria-label="Copy redirect URI"
                    >
                      {copied ? <Check size={14} className="text-teal" /> : <Copy size={14} />}
                    </button>
                  </div>
                </div>
              </div>
            )}
          </div>
        </div>

        <div className="text-xs text-ink-muted tabular-mono text-center lg:text-left">
          {window.location.origin}
        </div>
      </main>
    </div>
  );
};
