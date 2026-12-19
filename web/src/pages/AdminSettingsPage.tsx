import React, { useCallback, useEffect, useState } from 'react';
import { Check, Copy, Shield } from 'lucide-react';
import type { AdminSettings, AdminUserItem, OidcDiscoveryResult } from '../lib/api';
import { useAuth } from '../lib/auth';

interface AdminSettingsPageProps {
  api: {
    getAdminSettings: () => Promise<AdminSettings>;
    updateAdminSettings: (body: {
      serverName?: string;
      publicBaseUrl?: string | null;
      authMode?: 'LOCAL_AND_OIDC' | 'OIDC_ONLY' | 'LOCAL_ONLY';
      oidcEnabled?: boolean;
      authentikIssuerUrl?: string | null;
      authentikJwksUri?: string | null;
      authentikAndroidClientId?: string | null;
      authentikWebClientId?: string | null;
      authentikWebClientSecret?: string | null;
      apkDownloadUrl?: string;
    }) => Promise<AdminSettings>;
    testOidcDiscovery: (issuerUrl: string) => Promise<OidcDiscoveryResult>;
    getAdminUsers: () => Promise<{ users: AdminUserItem[] }>;
    setUserAdmin: (userId: string, isAdmin: boolean) => Promise<unknown>;
  };
}

export const AdminSettingsPage: React.FC<AdminSettingsPageProps> = ({ api }) => {
  const { reloadConfig } = useAuth();
  const [settings, setSettings] = useState<AdminSettings | null>(null);
  const [users, setUsers] = useState<AdminUserItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [savedBanner, setSavedBanner] = useState<string | null>(null);

  const [serverName, setServerName] = useState('');
  const [publicBaseUrl, setPublicBaseUrl] = useState('');
  const [authMode, setAuthMode] = useState<'LOCAL_AND_OIDC' | 'OIDC_ONLY' | 'LOCAL_ONLY'>('LOCAL_AND_OIDC');
  const [oidcEnabled, setOidcEnabled] = useState(false);
  const [issuerUrl, setIssuerUrl] = useState('');
  const [jwksUri, setJwksUri] = useState('');
  const [androidClientId, setAndroidClientId] = useState('');
  const [webClientId, setWebClientId] = useState('');
  const [webClientSecret, setWebClientSecret] = useState('');
  const [apkDownloadUrl, setApkDownloadUrl] = useState('');

  const [saving, setSaving] = useState(false);
  const [testing, setTesting] = useState(false);
  const [discovery, setDiscovery] = useState<OidcDiscoveryResult | null>(null);
  const [copiedKey, setCopiedKey] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [s, u] = await Promise.all([api.getAdminSettings(), api.getAdminUsers()]);
      setSettings(s);
      setUsers(u.users);
      setServerName(s.serverName);
      setPublicBaseUrl(s.publicBaseUrl);
      setAuthMode(s.authMode);
      setOidcEnabled(s.oidcEnabled);
      setIssuerUrl(s.authentikIssuerUrl ?? '');
      setJwksUri(s.authentikJwksUri ?? '');
      setAndroidClientId(s.authentikAndroidClientId ?? '');
      setWebClientId(s.authentikWebClientId ?? '');
      setApkDownloadUrl(s.apkDownloadUrl);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to load admin settings.');
    } finally {
      setLoading(false);
    }
  }, [api]);

  useEffect(() => {
    void load();
  }, [load]);

  function copyValue(key: string, value: string) {
    navigator.clipboard?.writeText(value).catch(() => {});
    setCopiedKey(key);
    setTimeout(() => setCopiedKey(null), 1600);
  }

  async function handleTestOidc() {
    setError(null);
    setDiscovery(null);
    if (!issuerUrl.trim()) {
      setError('Enter an Authentik Issuer URL first.');
      return;
    }
    setTesting(true);
    try {
      const res = await api.testOidcDiscovery(issuerUrl.trim());
      setDiscovery(res);
      setJwksUri(res.jwksUri);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'OIDC discovery failed.');
    } finally {
      setTesting(false);
    }
  }

  async function handleSave(e: React.FormEvent) {
    e.preventDefault();
    setError(null);
    setSavedBanner(null);
    setSaving(true);
    try {
      const updated = await api.updateAdminSettings({
        serverName: serverName.trim(),
        publicBaseUrl: publicBaseUrl.trim() || null,
        authMode,
        oidcEnabled,
        authentikIssuerUrl: issuerUrl.trim() || null,
        authentikJwksUri: jwksUri.trim() || null,
        authentikAndroidClientId: androidClientId.trim() || null,
        authentikWebClientId: webClientId.trim() || null,
        ...(webClientSecret.trim() ? { authentikWebClientSecret: webClientSecret.trim() } : {}),
        apkDownloadUrl: apkDownloadUrl.trim() || undefined,
      });
      setSettings(updated);
      setWebClientSecret('');
      await reloadConfig();
      setSavedBanner('Settings saved. Connected Android clients discover changes on next launch.');
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to save settings.');
    } finally {
      setSaving(false);
    }
  }

  async function toggleAdmin(user: AdminUserItem) {
    setError(null);
    try {
      await api.setUserAdmin(user.id, !user.isAdmin);
      const u = await api.getAdminUsers();
      setUsers(u.users);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to update user role.');
    }
  }

  if (loading && !settings) {
    return (
      <div className="space-y-4">
        <div className="text-xs uppercase tracking-[0.08em] text-ink-muted">Administration</div>
        <div className="gg-panel p-6 text-sm text-ink-secondary tabular-mono">Loading settings…</div>
      </div>
    );
  }

  const androidServerUrl = publicBaseUrl.trim() || window.location.origin;

  return (
    <div className="space-y-6">
      <header className="space-y-1">
        <div className="text-xs font-medium uppercase tracking-[0.08em] text-ink-muted">
          Administration
        </div>
        <h1 className="text-2xl font-semibold tracking-tight text-ink">Server settings</h1>
      </header>

      {error && (
        <div className="gg-error-banner" role="alert">
          {error}
        </div>
      )}
      {savedBanner && (
        <div className="px-4 py-3 rounded-md border border-teal-border bg-teal-soft text-xs text-teal flex items-center gap-2">
          <Check size={14} />
          <span>{savedBanner}</span>
        </div>
      )}

      <div className="grid grid-cols-1 lg:grid-cols-[minmax(0,65fr)_minmax(0,35fr)] gap-6 items-start">
        {/* Left 65%: Identity & OIDC Settings */}
        <form className="gg-panel p-6 space-y-6" onSubmit={handleSave}>
          <div className="space-y-4">
            <h2 className="text-sm font-semibold text-ink">Server &amp; single-URL onboarding</h2>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
              <div>
                <label className="gg-label" htmlFor="admin-server-name">Server name</label>
                <input
                  id="admin-server-name"
                  className="gg-input"
                  value={serverName}
                  onChange={(e) => setServerName(e.target.value)}
                  required
                />
              </div>
              <div>
                <label className="gg-label" htmlFor="admin-auth-mode">Auth mode</label>
                <select
                  id="admin-auth-mode"
                  className="gg-input"
                  value={authMode}
                  onChange={(e) =>
                    setAuthMode(e.target.value as 'LOCAL_AND_OIDC' | 'OIDC_ONLY' | 'LOCAL_ONLY')
                  }
                >
                  <option value="LOCAL_AND_OIDC">Local + Authentik OIDC</option>
                  <option value="OIDC_ONLY">Authentik OIDC only</option>
                  <option value="LOCAL_ONLY">Local accounts only</option>
                </select>
              </div>
            </div>

            <div>
              <label className="gg-label" htmlFor="admin-public-url">
                Public server URL (paste only this into Android)
              </label>
              <div className="flex gap-2">
                <input
                  id="admin-public-url"
                  className="gg-input tabular-mono flex-1"
                  value={publicBaseUrl}
                  onChange={(e) => setPublicBaseUrl(e.target.value)}
                />
                <button
                  type="button"
                  className="gg-btn-secondary gg-btn-sm shrink-0"
                  onClick={() => copyValue('server', androidServerUrl)}
                >
                  {copiedKey === 'server' ? <Check size={14} className="text-teal" /> : <Copy size={14} />}
                </button>
              </div>
            </div>

            <div>
              <label className="gg-label" htmlFor="admin-apk-url">Android APK download URL</label>
              <input
                id="admin-apk-url"
                className="gg-input tabular-mono"
                value={apkDownloadUrl}
                onChange={(e) => setApkDownloadUrl(e.target.value)}
              />
            </div>
          </div>

          <div className="pt-5 border-t border-hairline space-y-4">
            <div className="flex items-center justify-between gap-4">
              <h2 className="text-sm font-semibold text-ink">Authentik OIDC provider</h2>
              <label className="flex items-center gap-2 text-xs text-ink-secondary cursor-pointer">
                <input
                  type="checkbox"
                  checked={oidcEnabled}
                  onChange={(e) => setOidcEnabled(e.target.checked)}
                  className="accent-teal"
                />
                <span>Enabled</span>
              </label>
            </div>

            <div className="space-y-3.5">
              <div>
                <label className="gg-label" htmlFor="admin-issuer">Issuer URL</label>
                <div className="flex gap-2">
                  <input
                    id="admin-issuer"
                    className="gg-input tabular-mono flex-1"
                    value={issuerUrl}
                    onChange={(e) => setIssuerUrl(e.target.value)}
                    placeholder="https://auth.yourdomain.com/application/o/guildgain/"
                  />
                  <button
                    type="button"
                    className="gg-btn-secondary gg-btn-sm shrink-0"
                    onClick={handleTestOidc}
                    disabled={testing}
                  >
                    {testing ? 'Testing…' : 'Test discovery'}
                  </button>
                </div>
              </div>

              {discovery?.ok && (
                <div className="p-3 rounded-md bg-teal-soft border border-teal-border text-xs space-y-1">
                  <div className="text-teal font-medium">Discovery verified</div>
                  <div className="tabular-mono text-ink break-all">JWKS: {discovery.jwksUri}</div>
                  <div className="tabular-mono text-ink-secondary break-all">
                    Auth: {discovery.authorizationEndpoint}
                  </div>
                </div>
              )}

              <div>
                <label className="gg-label" htmlFor="admin-jwks">JWKS URI</label>
                <input
                  id="admin-jwks"
                  className="gg-input tabular-mono"
                  value={jwksUri}
                  onChange={(e) => setJwksUri(e.target.value)}
                  placeholder="Auto-resolved on save if blank"
                />
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
                <div>
                  <label className="gg-label" htmlFor="admin-android-cid">Android Client ID</label>
                  <input
                    id="admin-android-cid"
                    className="gg-input tabular-mono"
                    value={androidClientId}
                    onChange={(e) => setAndroidClientId(e.target.value)}
                  />
                </div>
                <div>
                  <label className="gg-label" htmlFor="admin-web-cid">Web Client ID</label>
                  <input
                    id="admin-web-cid"
                    className="gg-input tabular-mono"
                    value={webClientId}
                    onChange={(e) => setWebClientId(e.target.value)}
                    placeholder="Defaults to Android Client ID"
                  />
                </div>
              </div>

              <div>
                <label className="gg-label" htmlFor="admin-web-secret">
                  Web Client Secret {settings?.hasWebClientSecret ? '(configured · enter to replace)' : '(optional)'}
                </label>
                <input
                  id="admin-web-secret"
                  className="gg-input tabular-mono"
                  type="password"
                  value={webClientSecret}
                  onChange={(e) => setWebClientSecret(e.target.value)}
                  placeholder={settings?.hasWebClientSecret ? '••••••••••••' : 'Leave blank for Public PKCE'}
                />
              </div>
            </div>

            <div className="pt-2 space-y-2">
              <div className="text-xs font-medium text-ink-muted">Authentik redirect URIs</div>
              {[
                { key: 'web', label: 'Web', value: settings?.webRedirectUri || `${androidServerUrl}/auth/callback` },
                { key: 'android', label: 'Android', value: settings?.androidRedirectUri || 'com.guildgain.auth://callback' },
              ].map((item) => (
                <div key={item.key} className="flex items-center gap-2 text-xs">
                  <span className="w-14 text-ink-muted shrink-0">{item.label}</span>
                  <div className="flex-1 min-w-0 truncate tabular-mono px-2.5 py-1.5 rounded-sm bg-subtle border border-hairline text-ink">
                    {item.value}
                  </div>
                  <button
                    type="button"
                    className="gg-btn-ghost gg-btn-sm p-1.5 shrink-0"
                    onClick={() => copyValue(item.key, item.value)}
                    aria-label={`Copy ${item.label} redirect URI`}
                  >
                    {copiedKey === item.key ? <Check size={13} className="text-teal" /> : <Copy size={13} />}
                  </button>
                </div>
              ))}
            </div>
          </div>

          <div className="pt-4 border-t border-hairline flex justify-end">
            <button type="submit" className="gg-btn-primary" disabled={saving}>
              {saving ? 'Saving…' : 'Save settings'}
            </button>
          </div>
        </form>

        {/* Right 35%: Accounts & Admin Roles */}
        <aside className="gg-panel overflow-hidden">
          <div className="px-5 py-3.5 border-b border-hairline flex items-center justify-between">
            <h2 className="text-xs font-medium uppercase tracking-[0.06em] text-ink-muted">
              Accounts ({users.length})
            </h2>
            <Shield size={13} className="text-ink-muted" />
          </div>
          <div className="divide-y divide-hairline">
            {users.map((u) => (
              <div key={u.id} className="px-5 py-3.5 flex items-center justify-between gap-3">
                <div className="min-w-0">
                  <div className="text-sm font-medium text-ink truncate">{u.displayName}</div>
                  <div className="text-xs text-ink-muted tabular-mono truncate">
                    @{u.username} · {u.authType} · Lvl {u.level}
                  </div>
                </div>
                <button
                  type="button"
                  onClick={() => void toggleAdmin(u)}
                  className={
                    u.isAdmin
                      ? 'px-2.5 py-1 rounded-sm text-xs font-medium bg-teal-soft text-teal border border-teal-border shrink-0'
                      : 'gg-btn-ghost gg-btn-sm shrink-0'
                  }
                >
                  {u.isAdmin ? 'Admin' : 'Promote'}
                </button>
              </div>
            ))}
          </div>
        </aside>
      </div>
    </div>
  );
};
