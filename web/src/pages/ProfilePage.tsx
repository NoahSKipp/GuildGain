import React, { useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Download, LogOut, Settings } from 'lucide-react';
import {
  DEFAULT_USER_PREFERENCES,
  type ActivityLogItem,
  type MeResponse,
  type UserPreferences,
  type XpLedgerEntry,
} from '../lib/api';
import { useAuth } from '../lib/auth';
import { formatRelativeTime, getOrderedWeekdays } from '../lib/format';
import { Avatar } from '../components/Avatar';
import { PunchCardDotGrid, type PunchCardCell } from '../components/ExpressiveVisuals';
import { ProgressRing } from '../components/ProgressRing';

interface ProfilePageProps {
  me: MeResponse | null;
  preferences?: UserPreferences;
  xpHistory: XpLedgerEntry[];
  activities: ActivityLogItem[];
  onSignOut: () => void;
  onRefresh: () => Promise<void>;
  api: {
    updateMe: (body: { displayName?: string; username?: string }) => Promise<unknown>;
    uploadMyAvatar: (file: File) => Promise<{ avatarUrl: string }>;
  };
}

function localIsoDay(d: Date): string {
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
}

export const ProfilePage: React.FC<ProfilePageProps> = ({
  me,
  preferences = DEFAULT_USER_PREFERENCES,
  xpHistory,
  activities,
  onSignOut,
  onRefresh,
  api,
}) => {
  const navigate = useNavigate();
  const { config } = useAuth();
  const [editing, setEditing] = useState(false);
  const [displayName, setDisplayName] = useState(me?.user.displayName ?? '');
  const [username, setUsername] = useState(me?.user.username ?? '');
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const apkUrl = config?.apkDownloadUrl || 'https://github.com/NoahSKipp/GuildGain/releases/latest';
  const weekStartsOn = preferences.weekStartsOn;

  const { cells, activeDays, headers } = useMemo(() => {
    const activeSet = new Set<string>();
    for (const a of activities) {
      const parsed = new Date(a.recordedAt);
      if (!Number.isNaN(parsed.getTime())) {
        activeSet.add(localIsoDay(parsed));
      }
    }
    const now = new Date();
    const todayStart = new Date(now.getFullYear(), now.getMonth(), now.getDate());
    const offsetFromStart =
      weekStartsOn === 'SUNDAY' ? todayStart.getDay() : (todayStart.getDay() + 6) % 7;
    const currentWeekStart = new Date(
      todayStart.getFullYear(),
      todayStart.getMonth(),
      todayStart.getDate() - offsetFromStart,
    );
    const gridStart = new Date(
      currentWeekStart.getFullYear(),
      currentWeekStart.getMonth(),
      currentWeekStart.getDate() - 7 * 7,
    );

    const result: PunchCardCell[] = [];
    for (let i = 0; i < 56; i++) {
      const d = new Date(gridStart.getFullYear(), gridStart.getMonth(), gridStart.getDate() + i);
      const key = localIsoDay(d);
      const isFuture = d.getTime() > todayStart.getTime();
      const isToday = d.getTime() === todayStart.getTime();
      const isActive = activeSet.has(key);
      result.push({
        key,
        title: isFuture ? `${key} · Upcoming` : `${key}${isActive ? ' · Logged' : ''}`,
        state: isFuture
          ? 'FUTURE'
          : isToday && isActive
            ? 'TODAY_ACTIVE'
            : isToday
              ? 'TODAY_PENDING'
              : isActive
                ? 'CLEARED'
                : 'EMPTY',
      });
    }
    const count = result.filter((c) => c.state === 'CLEARED' || c.state === 'TODAY_ACTIVE').length;
    const columnHeaders = getOrderedWeekdays(weekStartsOn).map((w) => w.short);
    return { cells: result, activeDays: count, headers: columnHeaders };
  }, [activities, weekStartsOn]);

  async function handleSaveProfile(e: React.FormEvent) {
    e.preventDefault();
    setError(null);
    setNotice(null);
    if (!displayName.trim() || username.trim().length < 3) {
      setError('Display name is required and username must be at least 3 characters.');
      return;
    }
    try {
      await api.updateMe({ displayName: displayName.trim(), username: username.trim() });
      setEditing(false);
      setNotice('Profile updated.');
      await onRefresh();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to update profile.');
    }
  }

  return (
    <div className="space-y-6">
      <header className="flex flex-col sm:flex-row sm:items-end sm:justify-between gap-4">
        <div className="space-y-1">
          <div className="text-xs font-medium uppercase tracking-[0.08em] text-ink-muted">
            Account
          </div>
          <h1 className="text-2xl font-bold tracking-tight text-ink">Profile</h1>
        </div>
        <div className="flex items-center gap-2">
          <button
            type="button"
            className="gg-btn-secondary gg-btn-sm"
            onClick={() => navigate('/settings')}
          >
            <Settings size={14} />
            <span>Settings</span>
          </button>
          <button type="button" className="gg-btn-danger gg-btn-sm" onClick={onSignOut}>
            <LogOut size={14} />
            <span>Sign out</span>
          </button>
        </div>
      </header>

      {notice && <div className="gg-notice-banner" role="status">{notice}</div>}
      {error && <div className="gg-error-banner" role="alert">{error}</div>}

      <div className="grid grid-cols-1 lg:grid-cols-[minmax(0,65fr)_minmax(0,35fr)] gap-6 items-start">
        <div className="space-y-6 min-w-0">
          {/* Hevy-inspired athlete hero */}
          <section className="gg-panel p-6 space-y-5">
            <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-5">
              <div className="flex items-center gap-4 min-w-0">
                <label className="cursor-pointer shrink-0" title="Upload avatar">
                  <Avatar name={me?.user.displayName ?? 'Athlete'} avatarUrl={me?.user.avatarUrl} size={72} />
                  <input
                    type="file"
                    accept="image/png,image/jpeg,image/webp"
                    className="hidden"
                    onChange={async (e) => {
                      const file = e.target.files?.[0];
                      if (file) {
                        await api.uploadMyAvatar(file);
                        setNotice('Avatar updated.');
                        await onRefresh();
                      }
                    }}
                  />
                </label>
                <div className="space-y-1 min-w-0">
                  <h2 className="text-xl font-bold tracking-tight text-ink truncate">
                    {me?.user.displayName ?? 'Loading…'}
                  </h2>
                  <div className="text-xs text-ink-secondary tabular-mono truncate">
                    @{me?.user.username}
                    {me?.user.email ? ` · ${me.user.email}` : ''}
                  </div>
                  <button
                    type="button"
                    className="text-xs text-teal hover:underline font-semibold pt-0.5"
                    onClick={() => {
                      setDisplayName(me?.user.displayName ?? '');
                      setUsername(me?.user.username ?? '');
                      setEditing(!editing);
                    }}
                  >
                    {editing ? 'Cancel' : 'Edit profile'}
                  </button>
                </div>
              </div>

              <ProgressRing
                progress={me?.levelProgress.progress ?? 0}
                valueText={`L${me?.levelProgress.level ?? 1}`}
                labelText={`${me?.levelProgress.xpIntoCurrentLevel ?? 0}/${me?.levelProgress.xpForNextLevel ?? 100}`}
                size={88}
                strokeWidth={8}
                color="var(--accent-amber-arc)"
              />
            </div>

            <div className="grid grid-cols-3 gap-3">
              <div className="rounded-[16px] bg-subtle px-4 py-3 text-center">
                <div className="text-xl font-bold tabular-mono text-ink">
                  {me?.levelProgress.level ?? 1}
                </div>
                <div className="text-[11px] font-medium text-ink-muted">Level</div>
              </div>
              <div className="rounded-[16px] bg-subtle px-4 py-3 text-center">
                <div className="text-xl font-bold tabular-mono text-amber">
                  {(me?.user.totalXp ?? 0).toLocaleString()}
                </div>
                <div className="text-[11px] font-medium text-ink-muted">Total XP</div>
              </div>
              <div className="rounded-[16px] bg-subtle px-4 py-3 text-center">
                <div className="text-xl font-bold tabular-mono text-teal">
                  {me?.user.currentStreak ?? 0}d
                </div>
                <div className="text-[11px] font-medium text-ink-muted">
                  Streak · best {me?.user.longestStreak ?? 0}d
                </div>
              </div>
            </div>
          </section>

          {/* 8-Week Consistency Dot-Matrix Card aligned to user's weekStartsOn */}
          <section className="gg-panel p-6 space-y-3">
            <PunchCardDotGrid
              cells={cells}
              columns={7}
              columnHeaders={headers}
              title="8-week consistency"
              summaryLabel={`${activeDays} logged days`}
            />
            <p className="text-xs text-ink-secondary">
              Aligned to {weekStartsOn === 'SUNDAY' ? 'Sunday' : 'Monday'} start. Change week start, units, and daily goals in{' '}
              <button
                type="button"
                className="text-teal hover:underline font-semibold"
                onClick={() => navigate('/settings')}
              >
                Settings
              </button>
              .
            </p>
          </section>

          {editing && (
            <form className="gg-panel p-6 space-y-4" onSubmit={handleSaveProfile} noValidate>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                <div>
                  <label className="gg-label" htmlFor="profile-display">Display name</label>
                  <input
                    id="profile-display"
                    className="gg-input"
                    value={displayName}
                    onChange={(e) => setDisplayName(e.target.value)}
                    required
                  />
                </div>
                <div>
                  <label className="gg-label" htmlFor="profile-user">Username</label>
                  <input
                    id="profile-user"
                    className="gg-input tabular-mono"
                    value={username}
                    onChange={(e) => setUsername(e.target.value)}
                    required
                    minLength={3}
                  />
                </div>
              </div>
              <div className="flex justify-end">
                <button type="submit" className="gg-btn-primary">Save changes</button>
              </div>
            </form>
          )}

          {/* XP Ledger */}
          <section className="gg-panel overflow-hidden">
            <div className="px-5 py-3.5 border-b border-hairline/60 text-xs font-semibold uppercase tracking-[0.06em] text-ink-muted">
              XP ledger
            </div>
            {xpHistory.length === 0 ? (
              <div className="px-5 py-6 text-sm text-ink-secondary">
                Finish a competition in 1st or 2nd place to record XP awards.
              </div>
            ) : (
              <div className="divide-y divide-hairline/60">
                {xpHistory.map((entry) => (
                  <div key={entry.id} className="px-5 py-3.5 flex items-center justify-between gap-4">
                    <div className="min-w-0">
                      <div className="text-sm font-medium text-ink truncate">{entry.reason}</div>
                      <div className="text-xs text-ink-muted tabular-mono">
                        {entry.competitionName ? `${entry.competitionName} · ` : ''}
                        {formatRelativeTime(entry.createdAt)}
                      </div>
                    </div>
                    <span className="gg-xp-chip shrink-0">+{entry.amount} XP</span>
                  </div>
                ))}
              </div>
            )}
          </section>
        </div>

        <aside className="space-y-6 min-w-0">
          <section className="gg-panel p-5 space-y-3">
            <div className="text-xs font-semibold uppercase tracking-[0.06em] text-ink-muted">
              Android companion
            </div>
            <p className="text-xs text-ink-secondary leading-relaxed">
              Install the companion APK to sync steps, runs, workouts, and calories automatically from Google Health Connect.
            </p>
            <a href={apkUrl} target="_blank" rel="noreferrer" className="gg-btn-secondary w-full">
              <Download size={14} />
              <span>Download APK</span>
            </a>
          </section>

          <section className="gg-panel overflow-hidden">
            <div className="px-5 py-3.5 border-b border-hairline/60 text-xs font-semibold uppercase tracking-[0.06em] text-ink-muted">
              Milestones ({(me?.badges ?? []).filter((b) => b.unlocked).length}/{(me?.badges ?? []).length})
            </div>
            <div className="divide-y divide-hairline/60">
              {(me?.badges ?? []).map((b) => (
                <div key={b.id} className="px-5 py-3.5 flex items-start justify-between gap-3">
                  <div className="space-y-0.5 min-w-0">
                    <div className={`text-sm font-semibold ${b.unlocked ? 'text-ink' : 'text-ink-muted'}`}>
                      {b.title}
                    </div>
                    <div className="text-xs text-ink-muted">{b.description}</div>
                  </div>
                  <span
                    className={`text-xs tabular-mono shrink-0 ${
                      b.unlocked ? 'text-amber font-semibold' : 'text-ink-muted'
                    }`}
                  >
                    {b.unlocked ? 'Unlocked' : 'Locked'}
                  </span>
                </div>
              ))}
            </div>
          </section>
        </aside>
      </div>
    </div>
  );
};
