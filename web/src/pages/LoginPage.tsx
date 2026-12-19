import React, { useState } from 'react';
import { Check, ChevronDown, ChevronUp, Copy, Download, Moon, Sun } from 'lucide-react';
import { useAuth } from '../lib/auth';
import { GuildGainMark } from '../components/Layout';
import { ProgressRing } from '../components/ProgressRing';

interface LoginPageProps {
  theme: 'dark' | 'light';
  onToggleTheme: () => void;
  returnTo?: string;
}

export const LoginPage: React.FC<LoginPageProps> = ({ theme, onToggleTheme, returnTo = '/' }) => {
  const { config, startLogin } = useAuth();
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);
  const [showDetails, setShowDetails] = useState(false);

  const callbackUrl = `${window.location.origin}/auth/callback`;
  const apkUrl = config?.apkDownloadUrl || 'https://github.com/NoahSKipp/GuildGain/releases/latest';

  async function handleLogin() {
    setError(null);
    setLoading(true);
    try {
      await startLogin(returnTo);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to start Authentik login');
      setLoading(false);
    }
  }

  function handleCopy() {
    navigator.clipboard?.writeText(callbackUrl).catch(() => {});
    setCopied(true);
    setTimeout(() => setCopied(false), 1800);
  }

  return (
    <div className="login-shell">
      <header className="login-topbar">
        <div className="brand" style={{ padding: 0 }}>
          <div className="brand-mark">
            <GuildGainMark size={20} />
          </div>
          <span>GuildGain</span>
        </div>
        <button
          id="theme-toggle-btn"
          className="btn btn-ghost btn-sm"
          onClick={onToggleTheme}
          aria-label="Toggle theme"
        >
          {theme === 'dark' ? <Sun size={15} /> : <Moon size={15} />}
          <span>{theme === 'dark' ? 'Light' : 'Dark'}</span>
        </button>
      </header>

      <main className="login-main">
        {/* Left Calm Visual Preview */}
        <section className="login-preview-card" aria-label="GuildGain overview">
          <div style={{ textAlign: 'center' }}>
            <span className="eyebrow">Today&apos;s Focus</span>
          </div>

          <ProgressRing
            progress={0.78}
            valueText="78%"
            labelText="Weekly Goal"
            size={184}
            strokeWidth={14}
            color="var(--primary)"
          />

          <div className="login-preview-metrics">
            <div className="login-preview-tile">
              <div className="eyebrow" style={{ fontSize: 10 }}>Active</div>
              <div className="tnum" style={{ fontSize: 20, fontWeight: 700, marginTop: 4, color: 'var(--primary)' }}>
                10K
              </div>
              <div className="small muted" style={{ fontSize: 11 }}>Race</div>
            </div>
            <div className="login-preview-tile">
              <div className="eyebrow" style={{ fontSize: 10 }}>Guild Rank</div>
              <div className="tnum" style={{ fontSize: 20, fontWeight: 700, marginTop: 4, color: 'var(--amber)' }}>
                #1
              </div>
              <div className="small muted" style={{ fontSize: 11 }}>+480 XP</div>
            </div>
            <div className="login-preview-tile">
              <div className="eyebrow" style={{ fontSize: 10 }}>Streak</div>
              <div className="tnum" style={{ fontSize: 20, fontWeight: 700, marginTop: 4, color: 'var(--coral)' }}>
                7d
              </div>
              <div className="small muted" style={{ fontSize: 11 }}>Momentum</div>
            </div>
          </div>
        </section>

        {/* Right Sign-In Column */}
        <section className="login-form-col">
          <span className="eyebrow">Self-Hosted Social Fitness</span>
          <h1 className="login-headline">Move together. Earn every level.</h1>
          <p className="login-lead">
            Private fitness competitions for your guild — synced with Google Health Connect on Android and hosted on your own homelab.
          </p>

          {error && <div className="error-banner">{error}</div>}

          <div className="stack" style={{ gap: 10, marginTop: 4 }}>
            <button
              id="authentik-signin-btn"
              className="btn btn-primary btn-full"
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
              className="btn btn-outline btn-full"
            >
              <Download size={16} />
              Download Android Companion APK
            </a>
          </div>

          <div className="login-disclosure">
            <button
              id="server-details-toggle"
              type="button"
              className="login-disclosure-btn"
              onClick={() => setShowDetails((prev) => !prev)}
              aria-expanded={showDetails}
            >
              {showDetails ? <ChevronUp size={15} /> : <ChevronDown size={15} />}
              Server &amp; Authentik details
            </button>

            {showDetails && (
              <div className="login-disclosure-panel">
                <div className="small muted">
                  Issuer:{' '}
                  <span style={{ color: 'var(--text-primary)', wordBreak: 'break-all' }}>
                    {config?.authentikIssuerUrl || 'Loading…'}
                  </span>
                </div>
                <div className="small muted">
                  Client ID:{' '}
                  <span style={{ color: 'var(--text-primary)' }}>
                    {config?.authentikClientId || '—'}
                  </span>
                </div>
                <div className="stack" style={{ gap: 6 }}>
                  <span className="small muted">Web Redirect URI:</span>
                  <div className="row" style={{ gap: 6 }}>
                    <span className="code-pill" style={{ flex: 1 }}>
                      {callbackUrl}
                    </span>
                    <button
                      type="button"
                      className="btn btn-ghost btn-sm"
                      onClick={handleCopy}
                      title="Copy redirect URI"
                      aria-label="Copy redirect URI"
                    >
                      {copied ? <Check size={14} /> : <Copy size={14} />}
                    </button>
                  </div>
                </div>
              </div>
            )}
          </div>
        </section>
      </main>
    </div>
  );
};
