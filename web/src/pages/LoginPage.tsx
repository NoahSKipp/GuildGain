import React, { useState } from 'react';
import { Copy, Check, Download, Dumbbell, Lock, Moon, Sun } from 'lucide-react';
import { useAuth } from '../lib/auth';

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
      <div className="login-card stack" style={{ gap: 18 }}>
        <div className="row-between">
          <div className="row" style={{ gap: 12 }}>
            <div
              className="brand-mark"
              style={{ width: 46, height: 46, borderRadius: 14 }}
            >
              <Dumbbell size={24} />
            </div>
            <div>
              <h1 style={{ margin: 0, fontSize: 26, fontWeight: 800, letterSpacing: '-0.03em' }}>
                GuildGain
              </h1>
              <div className="small muted">Self-Hosted Social Fitness</div>
            </div>
          </div>
          <button
            className="btn btn-ghost btn-sm"
            onClick={onToggleTheme}
            aria-label="Toggle theme"
          >
            {theme === 'dark' ? <Sun size={16} /> : <Moon size={16} />}
          </button>
        </div>

        <p style={{ margin: 0, fontSize: 14, lineHeight: 1.55 }} className="muted">
          Compete with your guild in running, walking, strength volume, and cardio challenges.
          Sync automatically with Google Health Connect on Android, or log workouts right here in your browser.
        </p>

        <div
          className="card card-compact stack"
          style={{ background: 'var(--surface)', boxShadow: 'none', gap: 10 }}
        >
          <div className="row" style={{ gap: 8 }}>
            <Lock size={15} style={{ color: 'var(--amber)' }} />
            <span style={{ fontSize: 13, fontWeight: 700 }}>Authentik OIDC (PKCE)</span>
          </div>
          <div className="small muted">
            Issuer:{' '}
            <span style={{ color: 'var(--text-primary)' }}>
              {config?.authentikIssuerUrl || 'Loading server configuration…'}
            </span>
          </div>
          <div className="small muted">
            Client ID:{' '}
            <span style={{ color: 'var(--text-primary)' }}>
              {config?.authentikClientId || '—'}
            </span>
          </div>
          <div className="stack" style={{ gap: 6 }}>
            <span className="small muted">Web Redirect URI (add to Authentik provider):</span>
            <div className="row" style={{ gap: 6 }}>
              <span className="code-pill" style={{ flex: 1 }}>
                {callbackUrl}
              </span>
              <button className="btn btn-ghost btn-sm" onClick={handleCopy} title="Copy Redirect URI">
                {copied ? <Check size={14} /> : <Copy size={14} />}
              </button>
            </div>
          </div>
        </div>

        {error && <div className="error-banner">{error}</div>}

        <button className="btn btn-primary btn-full" onClick={handleLogin} disabled={loading}>
          {loading ? 'Redirecting to Authentik…' : 'Sign in with Authentik'}
        </button>

        <div
          style={{
            borderTop: '1px solid var(--border)',
            paddingTop: 14,
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            gap: 10,
            flexWrap: 'wrap',
          }}
        >
          <span className="small muted">Sync Health Connect on Android</span>
          <a
            href={apkUrl}
            target="_blank"
            rel="noreferrer"
            className="btn btn-tonal btn-sm"
          >
            <Download size={14} />
            Download Companion APK
          </a>
        </div>
      </div>
    </div>
  );
};
