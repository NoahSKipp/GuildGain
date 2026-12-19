import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Check, ChevronDown, ChevronUp, Moon, Sun } from 'lucide-react';
import { useAuth } from '../lib/auth';
import { GuildGainMark } from '../components/Layout';

interface SetupPageProps {
  theme: 'dark' | 'light';
  onToggleTheme: () => void;
}

interface HealthState {
  status: 'checking' | 'ok' | 'degraded' | 'unreachable';
  db?: string;
  redis?: string;
}

interface TestDiscoveryState {
  ok?: boolean;
  issuer?: string;
  jwksUri?: string;
  authorizationEndpoint?: string;
  error?: string;
}

export const SetupPage: React.FC<SetupPageProps> = ({ theme, onToggleTheme }) => {
  const navigate = useNavigate();
  const { config, completeSetupBootstrap } = useAuth();
  const [health, setHealth] = useState<HealthState>({ status: 'checking' });

  const [serverName, setServerName] = useState('GuildGain');
  const [publicBaseUrl, setPublicBaseUrl] = useState(() => window.location.origin);
  const [adminUsername, setAdminUsername] = useState('admin');
  const [adminDisplayName, setAdminDisplayName] = useState('Server Admin');
  const [adminEmail, setAdminEmail] = useState('');
  const [adminPassword, setAdminPassword] = useState('');
  const [authMode, setAuthMode] = useState<'LOCAL_AND_OIDC' | 'OIDC_ONLY' | 'LOCAL_ONLY'>('LOCAL_AND_OIDC');

  const [showOidc, setShowOidc] = useState(false);
  const [oidcEnabled, setOidcEnabled] = useState(false);
  const [issuerUrl, setIssuerUrl] = useState('');
  const [androidClientId, setAndroidClientId] = useState('guildgain-android');
  const [webClientId, setWebClientId] = useState('');
  const [webClientSecret, setWebClientSecret] = useState('');
  const [jwksUri, setJwksUri] = useState('');

  const [testingOidc, setTestingOidc] = useState(false);
  const [testResult, setTestResult] = useState<TestDiscoveryState | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (config && !config.setupRequired) {
      navigate('/login', { replace: true });
    }
  }, [config, navigate]);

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
        setHealth(
          res.ok && data.status === 'ok'
            ? { status: 'ok', db: data.db ?? 'ok', redis: data.redis ?? 'ok' }
            : { status: 'degraded', db: data.db, redis: data.redis },
        );
      })
      .catch(() => {
        if (active) setHealth({ status: 'unreachable' });
      });
    return () => {
      active = false;
    };
  }, []);

  async function handleTestDiscovery() {
    if (!issuerUrl.trim()) {
      setTestResult({ error: 'Enter your Authentik Issuer URL first.' });
      return;
    }
    setTestingOidc(true);
    setTestResult(null);
    try {
      const normalized = issuerUrl.trim().endsWith('/') ? issuerUrl.trim() : `${issuerUrl.trim()}/`;
      const res = await fetch(`${normalized}.well-known/openid-configuration`, {
        headers: { Accept: 'application/json' },
      });
      if (!res.ok) {
        throw new Error(`Discovery returned HTTP ${res.status}. You can still save and let the server fetch it on boot.`);
      }
      const doc = (await res.json()) as {
        issuer?: string;
        jwks_uri?: string;
        authorization_endpoint?: string;
      };
      if (doc.jwks_uri) setJwksUri(doc.jwks_uri);
      setTestResult({
        ok: true,
        issuer: doc.issuer || normalized,
        jwksUri: doc.jwks_uri,
        authorizationEndpoint: doc.authorization_endpoint,
      });
    } catch (err) {
      setTestResult({
        error:
          err instanceof Error
            ? err.message
            : 'Browser could not reach OIDC discovery (CORS or network). Server will validate on save.',
      });
    } finally {
      setTestingOidc(false);
    }
  }

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setError(null);
    if (adminUsername.trim().length < 3) {
      setError('Admin username must be at least 3 characters.');
      return;
    }
    if (adminPassword.length < 8) {
      setError('Admin password must be at least 8 characters.');
      return;
    }
    if (oidcEnabled && (!issuerUrl.trim() || !androidClientId.trim())) {
      setError('Enter Authentik Issuer URL and Client ID, or disable OIDC for now.');
      return;
    }

    setSubmitting(true);
    try {
      await completeSetupBootstrap({
        serverName: serverName.trim() || 'GuildGain',
        publicBaseUrl: publicBaseUrl.trim() || window.location.origin,
        adminUsername: adminUsername.trim(),
        adminDisplayName: adminDisplayName.trim() || adminUsername.trim(),
        adminEmail: adminEmail.trim() || undefined,
        adminPassword,
        authMode,
        oidcEnabled,
        authentikIssuerUrl: oidcEnabled ? issuerUrl.trim() : undefined,
        authentikJwksUri: oidcEnabled && jwksUri.trim() ? jwksUri.trim() : undefined,
        authentikAndroidClientId: oidcEnabled ? androidClientId.trim() : undefined,
        authentikWebClientId: oidcEnabled && webClientId.trim() ? webClientId.trim() : undefined,
        authentikWebClientSecret:
          oidcEnabled && webClientSecret.trim() ? webClientSecret.trim() : undefined,
      });
      navigate('/', { replace: true });
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to finish setup.');
      setSubmitting(false);
    }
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
      {/* Left 40%: Context & Setup Checklist */}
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
              First-run setup
            </p>
            <h1 className="text-2xl sm:text-3xl font-semibold tracking-tight text-ink leading-tight">
              Configure this server once for web and Android.
            </h1>
            <p className="text-sm text-ink-secondary leading-relaxed">
              Friends only enter this server&apos;s URL in the Android app. Authentication providers and server defaults are discovered automatically.
            </p>
          </div>

          <dl className="divide-y divide-hairline border-y border-hairline text-xs">
            <div className="py-2.5 flex items-center justify-between gap-4">
              <dt className="text-ink-secondary">1. Admin account</dt>
              <dd className="tabular-mono text-teal font-medium">Required</dd>
            </div>
            <div className="py-2.5 flex items-center justify-between gap-4">
              <dt className="text-ink-secondary">2. Authentik OIDC</dt>
              <dd className="tabular-mono text-ink-muted font-medium">
                {oidcEnabled ? 'Enabled' : 'Optional'}
              </dd>
            </div>
            <div className="py-2.5 flex items-center justify-between gap-4">
              <dt className="text-ink-secondary">3. Android setup</dt>
              <dd className="tabular-mono text-ink font-medium">Single URL</dd>
            </div>
          </dl>
        </div>

        <div className="pt-4 border-t border-hairline space-y-1.5" aria-live="polite">
          <div className="flex items-center gap-2 text-xs text-ink">
            <span className={`w-2 h-2 rounded-full shrink-0 ${healthDotColor}`} />
            <span className="tabular-mono">{healthLabel}</span>
          </div>
          <div className="text-xs text-ink-muted tabular-mono truncate">
            {window.location.origin}
          </div>
        </div>
      </aside>

      {/* Right 60%: Clean Borderless Setup Form */}
      <main className="flex flex-col px-7 py-8 sm:px-12 lg:px-16 lg:py-10 overflow-y-auto">
        <div className="flex justify-end mb-6">
          <button
            type="button"
            className="gg-btn-ghost gg-btn-sm"
            onClick={onToggleTheme}
            aria-label={theme === 'dark' ? 'Switch to light mode' : 'Switch to dark mode'}
          >
            {theme === 'dark' ? <Sun size={14} /> : <Moon size={14} />}
            <span>{theme === 'dark' ? 'Light' : 'Dark'}</span>
          </button>
        </div>

        <form className="w-full max-w-[480px] mx-auto space-y-7 pb-10" onSubmit={handleSubmit} noValidate>
          <div className="space-y-1.5">
            <h2 className="text-2xl font-semibold tracking-tight text-ink">Initialize server</h2>
            <p className="text-sm text-ink-secondary">
              Create your administrator account. You can change authentication settings anytime under Admin.
            </p>
          </div>

          <section className="space-y-4">
            <div className="text-xs font-medium uppercase tracking-[0.06em] text-ink-muted">
              Server identity
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
              <div>
                <label className="gg-label" htmlFor="setup-server-name">Server name</label>
                <input
                  id="setup-server-name"
                  className="gg-input"
                  value={serverName}
                  onChange={(e) => setServerName(e.target.value)}
                  placeholder="Northside Homelab"
                  required
                />
              </div>
              <div>
                <label className="gg-label" htmlFor="setup-public-url">Public URL</label>
                <input
                  id="setup-public-url"
                  className="gg-input tabular-mono"
                  value={publicBaseUrl}
                  onChange={(e) => setPublicBaseUrl(e.target.value)}
                  placeholder="https://guildgain.yourdomain.com"
                />
              </div>
            </div>
          </section>

          <section className="space-y-4 pt-2 border-t border-hairline">
            <div className="text-xs font-medium uppercase tracking-[0.06em] text-ink-muted">
              Administrator account
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
              <div>
                <label className="gg-label" htmlFor="setup-admin-user">Username</label>
                <input
                  id="setup-admin-user"
                  className="gg-input tabular-mono"
                  value={adminUsername}
                  onChange={(e) => setAdminUsername(e.target.value)}
                  autoComplete="username"
                  required
                />
              </div>
              <div>
                <label className="gg-label" htmlFor="setup-admin-name">Display name</label>
                <input
                  id="setup-admin-name"
                  className="gg-input"
                  value={adminDisplayName}
                  onChange={(e) => setAdminDisplayName(e.target.value)}
                  required
                />
              </div>
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
              <div>
                <label className="gg-label" htmlFor="setup-admin-email">Email (optional)</label>
                <input
                  id="setup-admin-email"
                  className="gg-input"
                  type="email"
                  value={adminEmail}
                  onChange={(e) => setAdminEmail(e.target.value)}
                  autoComplete="email"
                />
              </div>
              <div>
                <label className="gg-label" htmlFor="setup-admin-pass">Password (8+ chars)</label>
                <input
                  id="setup-admin-pass"
                  className="gg-input"
                  type="password"
                  value={adminPassword}
                  onChange={(e) => setAdminPassword(e.target.value)}
                  autoComplete="new-password"
                  minLength={8}
                  required
                />
              </div>
            </div>
            <div>
              <label className="gg-label" htmlFor="setup-auth-mode">Sign-in policy</label>
              <select
                id="setup-auth-mode"
                className="gg-input"
                value={authMode}
                onChange={(e) =>
                  setAuthMode(e.target.value as 'LOCAL_AND_OIDC' | 'OIDC_ONLY' | 'LOCAL_ONLY')
                }
              >
                <option value="LOCAL_AND_OIDC">Local accounts + Authentik OIDC</option>
                <option value="LOCAL_ONLY">Local accounts only</option>
                <option value="OIDC_ONLY">Authentik OIDC only</option>
              </select>
            </div>
          </section>

          <section className="pt-2 border-t border-hairline">
            <button
              type="button"
              className="w-full flex items-center justify-between text-xs font-medium text-ink-secondary hover:text-ink transition-colors duration-150 ease-out py-1"
              onClick={() => setShowOidc((prev) => !prev)}
              aria-expanded={showOidc}
            >
              <span>Configure Authentik OIDC (optional)</span>
              {showOidc ? <ChevronUp size={14} /> : <ChevronDown size={14} />}
            </button>

            {showOidc && (
              <div className="mt-4 space-y-3.5">
                <label className="flex items-center gap-2 text-xs text-ink cursor-pointer">
                  <input
                    type="checkbox"
                    checked={oidcEnabled}
                    onChange={(e) => setOidcEnabled(e.target.checked)}
                    className="accent-teal"
                  />
                  <span>Enable Authentik OIDC sign-in for Web &amp; Android</span>
                </label>

                {oidcEnabled && (
                  <div className="space-y-3.5 pt-1">
                    <div>
                      <label className="gg-label" htmlFor="setup-issuer">Issuer URL</label>
                      <div className="flex gap-2">
                        <input
                          id="setup-issuer"
                          className="gg-input tabular-mono flex-1"
                          value={issuerUrl}
                          onChange={(e) => setIssuerUrl(e.target.value)}
                          placeholder="https://auth.yourdomain.com/application/o/guildgain/"
                        />
                        <button
                          type="button"
                          className="gg-btn-secondary gg-btn-sm shrink-0"
                          onClick={handleTestDiscovery}
                          disabled={testingOidc}
                        >
                          {testingOidc ? 'Testing…' : 'Test'}
                        </button>
                      </div>
                    </div>

                    {testResult?.ok && (
                      <div className="px-3 py-2 rounded-md border border-teal-border bg-teal-soft text-xs text-teal flex items-start gap-2">
                        <Check size={14} className="shrink-0 mt-0.5" />
                        <div className="tabular-mono break-all">
                          Discovered JWKS: {testResult.jwksUri}
                        </div>
                      </div>
                    )}
                    {testResult?.error && (
                      <div className="px-3 py-2 rounded-md border border-hairline bg-subtle text-xs text-ink-secondary">
                        {testResult.error}
                      </div>
                    )}

                    <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
                      <div>
                        <label className="gg-label" htmlFor="setup-android-cid">Android Client ID</label>
                        <input
                          id="setup-android-cid"
                          className="gg-input tabular-mono"
                          value={androidClientId}
                          onChange={(e) => setAndroidClientId(e.target.value)}
                        />
                      </div>
                      <div>
                        <label className="gg-label" htmlFor="setup-web-cid">Web Client ID (optional)</label>
                        <input
                          id="setup-web-cid"
                          className="gg-input tabular-mono"
                          value={webClientId}
                          onChange={(e) => setWebClientId(e.target.value)}
                          placeholder="Same as Android"
                        />
                      </div>
                    </div>
                    <div>
                      <label className="gg-label" htmlFor="setup-web-secret">Web Client Secret (optional)</label>
                      <input
                        id="setup-web-secret"
                        className="gg-input tabular-mono"
                        type="password"
                        value={webClientSecret}
                        onChange={(e) => setWebClientSecret(e.target.value)}
                        placeholder="Leave blank for Public PKCE client"
                      />
                    </div>
                    <div>
                      <label className="gg-label" htmlFor="setup-jwks">JWKS URI (auto-discovered if blank)</label>
                      <input
                        id="setup-jwks"
                        className="gg-input tabular-mono"
                        value={jwksUri}
                        onChange={(e) => setJwksUri(e.target.value)}
                        placeholder="https://auth.yourdomain.com/application/o/guildgain/jwks/"
                      />
                    </div>
                  </div>
                )}
              </div>
            )}
          </section>

          {error && (
            <div className="gg-error-banner" role="alert">
              {error}
            </div>
          )}

          <button type="submit" className="gg-btn-primary w-full py-3" disabled={submitting}>
            {submitting ? 'Initializing server…' : 'Complete setup'}
          </button>
        </form>
      </main>
    </div>
  );
};
