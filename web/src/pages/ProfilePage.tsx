import React, { useState } from 'react';
import { Download, LogOut, Moon, Sun, Star } from 'lucide-react';
import type { MeResponse, XpLedgerEntry } from '../lib/api';
import { useAuth } from '../lib/auth';
import { formatRelativeTime } from '../lib/format';
import { Avatar } from '../components/Avatar';
import { ProgressRing } from '../components/ProgressRing';

interface ProfilePageProps {
  me: MeResponse | null;
  xpHistory: XpLedgerEntry[];
  theme: 'dark' | 'light';
  onToggleTheme: () => void;
  onSignOut: () => void;
  onRefresh: () => Promise<void>;
  api: {
    updateMe: (body: { displayName?: string; username?: string }) => Promise<unknown>;
    uploadMyAvatar: (file: File) => Promise<{ avatarUrl: string }>;
  };
}

export const ProfilePage: React.FC<ProfilePageProps> = ({
  me,
  xpHistory,
  theme,
  onToggleTheme,
  onSignOut,
  onRefresh,
  api,
}) => {
  const { config } = useAuth();
  const [editing, setEditing] = useState(false);
  const [displayName, setDisplayName] = useState(me?.user.displayName ?? '');
  const [username, setUsername] = useState(me?.user.username ?? '');
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const apkUrl = config?.apkDownloadUrl || 'https://github.com/NoahSKipp/GuildGain/releases/latest';

  async function handleSaveProfile(e: React.FormEvent) {
    e.preventDefault();
    setError(null);
    setNotice(null);
    try {
      await api.updateMe({ displayName: displayName.trim(), username: username.trim() });
      setEditing(false);
      setNotice('Profile updated.');
      await onRefresh();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to update profile');
    }
  }

  return (
    <div className="stack" style={{ gap: 20 }}>
      <div className="page-header" style={{ marginBottom: 0 }}>
        <h1 className="page-title">Profile</h1>
        <div className="row">
          <button className="btn btn-ghost btn-sm" onClick={onToggleTheme}>
            {theme === 'dark' ? <Sun size={14} /> : <Moon size={14} />}
            {theme === 'dark' ? 'Light Mode' : 'Dark Mode'}
          </button>
          <button className="btn btn-danger btn-sm" onClick={onSignOut}>
            <LogOut size={14} /> Sign Out
          </button>
        </div>
      </div>

      {notice && <div className="success-banner">{notice}</div>}
      {error && <div className="error-banner">{error}</div>}

      <div className="card row-between">
        <div className="row" style={{ gap: 18 }}>
          <label style={{ cursor: 'pointer' }} title="Click to upload a new avatar">
            <Avatar name={me?.user.displayName ?? 'Athlete'} avatarUrl={me?.user.avatarUrl} size={74} />
            <input
              type="file"
              accept="image/png,image/jpeg,image/webp"
              style={{ display: 'none' }}
              onChange={async (e) => {
                const file = e.target.files?.[0];
                if (file) {
                  await api.uploadMyAvatar(file);
                  setNotice('Avatar uploaded.');
                  await onRefresh();
                }
              }}
            />
          </label>
          <div className="stack" style={{ gap: 4 }}>
            <div style={{ fontSize: 22, fontWeight: 800 }}>{me?.user.displayName ?? 'Loading…'}</div>
            <div className="small muted">@{me?.user.username} {me?.user.email ? `• ${me.user.email}` : ''}</div>
            <div className="row wrap" style={{ gap: 6, marginTop: 4 }}>
              <span className="pill pill-xp">{(me?.user.totalXp ?? 0).toLocaleString()} XP</span>
              <span className="pill pill-coral">Streak {me?.user.currentStreak ?? 0}d (Best {me?.user.longestStreak ?? 0}d)</span>
              <button
                className="btn btn-ghost btn-sm"
                onClick={() => {
                  setDisplayName(me?.user.displayName ?? '');
                  setUsername(me?.user.username ?? '');
                  setEditing(!editing);
                }}
              >
                {editing ? 'Cancel' : 'Edit Profile'}
              </button>
            </div>
          </div>
        </div>
        <ProgressRing
          progress={me?.levelProgress.progress ?? 0}
          valueText={`L${me?.levelProgress.level ?? 1}`}
          labelText={`${me?.levelProgress.xpIntoCurrentLevel ?? 0}/${me?.levelProgress.xpForNextLevel ?? 100}`}
          color="var(--amber)"
          size={88}
        />
      </div>

      {editing && (
        <form className="card stack" onSubmit={handleSaveProfile}>
          <div className="grid-2">
            <div className="field">
              <label>Display Name</label>
              <input className="input" value={displayName} onChange={(e) => setDisplayName(e.target.value)} required />
            </div>
            <div className="field">
              <label>Username</label>
              <input className="input" value={username} onChange={(e) => setUsername(e.target.value)} required minLength={3} />
            </div>
          </div>
          <div className="row" style={{ justifyContent: 'flex-end' }}>
            <button type="submit" className="btn btn-primary">Save Changes</button>
          </div>
        </form>
      )}

      {/* Companion APK Banner */}
      <div className="card row-between" style={{ background: 'var(--primary-soft)', borderColor: 'transparent' }}>
        <div className="stack" style={{ gap: 4 }}>
          <div style={{ fontWeight: 700 }}>Android Companion App (Google Health Connect)</div>
          <div className="small muted">
            Install the companion APK to sync steps, runs, workouts, and active calories automatically every hour.
          </div>
        </div>
        <a href={apkUrl} target="_blank" rel="noreferrer" className="btn btn-primary">
          <Download size={16} /> Download APK
        </a>
      </div>

      {/* Badges */}
      <div className="stack">
        <h2 style={{ margin: 0, fontSize: 20 }}>Badges</h2>
        <div className="grid-3">
          {(me?.badges ?? []).map((b) => (
            <div
              key={b.id}
              className="card card-compact stack"
              style={{
                gap: 4,
                background: b.unlocked ? 'var(--amber-soft)' : 'var(--surface-card)',
                borderColor: b.unlocked ? 'rgba(255, 184, 0, 0.35)' : 'var(--border)',
              }}
            >
              <div className="row" style={{ gap: 6, color: b.unlocked ? 'var(--amber)' : 'var(--text-secondary)', fontWeight: 700 }}>
                <Star size={14} />
                {b.title}
              </div>
              <div className="small muted">{b.description}</div>
            </div>
          ))}
        </div>
      </div>

      {/* XP History */}
      <div className="stack">
        <h2 style={{ margin: 0, fontSize: 20 }}>XP History</h2>
        {xpHistory.length === 0 ? (
          <div className="card small muted">Win competitions to start building your XP ledger.</div>
        ) : (
          <div className="stack">
            {xpHistory.map((entry) => (
              <div key={entry.id} className="card card-compact row-between">
                <div className="stack" style={{ gap: 2 }}>
                  <div style={{ fontWeight: 600 }}>{entry.reason}</div>
                  <div className="small muted">
                    {entry.competitionName ? `${entry.competitionName} • ` : ''}
                    {formatRelativeTime(entry.createdAt)}
                  </div>
                </div>
                <span className="pill pill-xp">+{entry.amount} XP</span>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
};
