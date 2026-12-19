import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowLeft, Download, LogOut, Monitor, Moon, Server, Sun } from 'lucide-react';
import type {
  LeaderboardScopePref,
  MeResponse,
  UnitSystem,
  UserPreferences,
  UserPreferencesPatch,
  WeekStartDay,
} from '../lib/api';
import { useAuth } from '../lib/auth';

export type ThemeMode = 'system' | 'dark' | 'light';

interface SettingsPageProps {
  me: MeResponse | null;
  preferences: UserPreferences;
  themeMode: ThemeMode;
  onChangeThemeMode: (mode: ThemeMode) => void;
  onUpdatePreferences: (patch: UserPreferencesPatch) => Promise<void>;
  onSignOut: () => void;
  onRefresh: () => Promise<void>;
  api: {
    updateMe: (body: { displayName?: string; username?: string }) => Promise<unknown>;
  };
}

const STEP_PRESETS = [6000, 8000, 10000, 12000];
const ACTIVE_MINUTE_PRESETS = [30, 45, 60, 90];

export const SettingsPage: React.FC<SettingsPageProps> = ({
  me,
  preferences,
  themeMode,
  onChangeThemeMode,
  onUpdatePreferences,
  onSignOut,
  onRefresh,
  api,
}) => {
  const { config } = useAuth();
  const [stepsInput, setStepsInput] = useState(String(preferences.dailyStepsGoal));
  const [minutesInput, setMinutesInput] = useState(String(preferences.dailyActiveMinutesGoal));
  const [displayName, setDisplayName] = useState(me?.user.displayName ?? '');
  const [username, setUsername] = useState(me?.user.username ?? '');
  const [savingGoals, setSavingGoals] = useState(false);
  const [savingProfile, setSavingProfile] = useState(false);
  const [savingToggle, setSavingToggle] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    setStepsInput(String(preferences.dailyStepsGoal));
    setMinutesInput(String(preferences.dailyActiveMinutesGoal));
  }, [preferences.dailyStepsGoal, preferences.dailyActiveMinutesGoal]);

  useEffect(() => {
    if (me?.user) {
      setDisplayName(me.user.displayName);
      setUsername(me.user.username);
    }
  }, [me?.user.displayName, me?.user.username]);

  const apkUrl = config?.apkDownloadUrl || 'https://github.com/NoahSKipp/GuildGain/releases/latest';

  async function applyPatch(key: string, patch: UserPreferencesPatch, message: string) {
    setError(null);
    setNotice(null);
    setSavingToggle(key);
    try {
      await onUpdatePreferences(patch);
      setNotice(message);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to save preference.');
    } finally {
      setSavingToggle(null);
    }
  }

  async function handleSaveGoals(e: React.FormEvent) {
    e.preventDefault();
    setError(null);
    setNotice(null);
    const steps = Math.round(Number(stepsInput));
    const minutes = Math.round(Number(minutesInput));
    if (!Number.isFinite(steps) || steps < 1000 || steps > 100000) {
      setError('Daily steps goal must be between 1,000 and 100,000.');
      return;
    }
    if (!Number.isFinite(minutes) || minutes < 5 || minutes > 600) {
      setError('Daily active minutes goal must be between 5 and 600.');
      return;
    }
    setSavingGoals(true);
    try {
      await onUpdatePreferences({ dailyStepsGoal: steps, dailyActiveMinutesGoal: minutes });
      setNotice('Daily targets saved.');
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to save daily targets.');
    } finally {
      setSavingGoals(false);
    }
  }

  async function handleSaveProfile(e: React.FormEvent) {
    e.preventDefault();
    setError(null);
    setNotice(null);
    if (!displayName.trim() || username.trim().length < 3) {
      setError('Display name is required and username must be at least 3 characters.');
      return;
    }
    setSavingProfile(true);
    try {
      await api.updateMe({ displayName: displayName.trim(), username: username.trim() });
      await onRefresh();
      setNotice('Account details updated.');
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to update account details.');
    } finally {
      setSavingProfile(false);
    }
  }

  return (
    <div className="max-w-3xl space-y-6">
      <header className="space-y-2">
        <Link
          to="/profile"
          className="inline-flex items-center gap-1.5 text-xs font-semibold text-ink-secondary hover:text-ink transition-colors"
        >
          <ArrowLeft size={14} />
          <span>Back to Profile</span>
        </Link>
        <div className="space-y-1">
          <div className="text-xs font-medium uppercase tracking-[0.08em] text-ink-muted">
            Preferences
          </div>
          <h1 className="text-2xl font-bold tracking-tight text-ink">Settings</h1>
        </div>
      </header>

      {notice && <div className="gg-notice-banner" role="status">{notice}</div>}
      {error && <div className="gg-error-banner" role="alert">{error}</div>}

      {/* Calendar & Units (synced across devices) */}
      <section className="gg-panel p-6 space-y-5">
        <div className="space-y-1">
          <h2 className="text-base font-bold text-ink">Calendar &amp; units</h2>
          <p className="text-xs text-ink-secondary">
            Synced to your account across Web and Android.
          </p>
        </div>

        <div className="space-y-4">
          <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
            <div>
              <div className="text-sm font-semibold text-ink">Week starts on</div>
              <div className="text-xs text-ink-secondary tabular-mono">
                {preferences.weekStartsOn === 'SUNDAY'
                  ? 'Calendar grids & weekly rhythm run Sun – Sat'
                  : 'Calendar grids & weekly rhythm run Mon – Sun'}
              </div>
            </div>
            <div className="inline-flex p-1 rounded-full bg-subtle border border-hairline self-start sm:self-auto">
              {(['MONDAY', 'SUNDAY'] as WeekStartDay[]).map((day) => {
                const active = preferences.weekStartsOn === day;
                return (
                  <button
                    key={day}
                    type="button"
                    disabled={savingToggle === 'weekStartsOn'}
                    onClick={() =>
                      void applyPatch(
                        'weekStartsOn',
                        { weekStartsOn: day },
                        `Weeks now start on ${day === 'SUNDAY' ? 'Sunday' : 'Monday'}.`,
                      )
                    }
                    className={`px-4 py-1.5 rounded-full text-xs font-semibold transition-colors duration-150 ${
                      active
                        ? 'bg-teal-soft text-teal'
                        : 'text-ink-secondary hover:text-ink'
                    }`}
                  >
                    {day === 'SUNDAY' ? 'Sunday' : 'Monday'}
                  </button>
                );
              })}
            </div>
          </div>

          <div className="border-t border-hairline/60 pt-4 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
            <div>
              <div className="text-sm font-semibold text-ink">Units</div>
              <div className="text-xs text-ink-secondary">
                Controls display for distance and strength volume.
              </div>
            </div>
            <div className="inline-flex p-1 rounded-full bg-subtle border border-hairline self-start sm:self-auto">
              {([
                { key: 'METRIC', label: 'Metric · km, kg' },
                { key: 'IMPERIAL', label: 'Imperial · mi, lb' },
              ] as Array<{ key: UnitSystem; label: string }>).map((opt) => {
                const active = preferences.unitSystem === opt.key;
                return (
                  <button
                    key={opt.key}
                    type="button"
                    disabled={savingToggle === 'unitSystem'}
                    onClick={() =>
                      void applyPatch(
                        'unitSystem',
                        { unitSystem: opt.key },
                        `Units switched to ${opt.key === 'IMPERIAL' ? 'Imperial (mi, lb)' : 'Metric (km, kg)'}.`,
                      )
                    }
                    className={`px-3.5 py-1.5 rounded-full text-xs font-semibold transition-colors duration-150 whitespace-nowrap ${
                      active
                        ? 'bg-teal-soft text-teal'
                        : 'text-ink-secondary hover:text-ink'
                    }`}
                  >
                    {opt.label}
                  </button>
                );
              })}
            </div>
          </div>

          <div className="border-t border-hairline/60 pt-4 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
            <div>
              <div className="text-sm font-semibold text-ink">Default guild leaderboard</div>
              <div className="text-xs text-ink-secondary">
                Initial ranking tab shown on the Today dashboard.
              </div>
            </div>
            <div className="inline-flex p-1 rounded-full bg-subtle border border-hairline self-start sm:self-auto">
              {([
                { key: 'monthly', label: 'Monthly' },
                { key: 'all_time', label: 'All-time' },
                { key: 'streaks', label: 'Streaks' },
              ] as Array<{ key: LeaderboardScopePref; label: string }>).map((opt) => {
                const active = preferences.defaultLeaderboardScope === opt.key;
                return (
                  <button
                    key={opt.key}
                    type="button"
                    disabled={savingToggle === 'defaultLeaderboardScope'}
                    onClick={() =>
                      void applyPatch(
                        'defaultLeaderboardScope',
                        { defaultLeaderboardScope: opt.key },
                        `Default guild leaderboard set to ${opt.label}.`,
                      )
                    }
                    className={`px-3 py-1.5 rounded-full text-xs font-semibold transition-colors duration-150 whitespace-nowrap ${
                      active
                        ? 'bg-teal-soft text-teal'
                        : 'text-ink-secondary hover:text-ink'
                    }`}
                  >
                    {opt.label}
                  </button>
                );
              })}
            </div>
          </div>
        </div>
      </section>

      {/* Daily Targets */}
      <form className="gg-panel p-6 space-y-5" onSubmit={handleSaveGoals} noValidate>
        <div className="space-y-1">
          <h2 className="text-base font-bold text-ink">Daily targets</h2>
          <p className="text-xs text-ink-secondary">
            Used for progress bars on your Daily Pulse tiles across devices.
          </p>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-5">
          <div className="space-y-2.5">
            <label className="gg-label" htmlFor="settings-steps-goal">
              Daily steps goal
            </label>
            <input
              id="settings-steps-goal"
              type="number"
              min={1000}
              max={100000}
              step={500}
              className="gg-input tabular-mono"
              value={stepsInput}
              onChange={(e) => setStepsInput(e.target.value)}
            />
            <div className="flex flex-wrap gap-1.5">
              {STEP_PRESETS.map((val) => (
                <button
                  key={val}
                  type="button"
                  onClick={() => setStepsInput(String(val))}
                  className={`px-2.5 py-1 rounded-full text-[11px] font-semibold tabular-mono border transition-colors ${
                    Number(stepsInput) === val
                      ? 'bg-teal-soft text-teal border-teal-border'
                      : 'bg-subtle text-ink-secondary border-hairline hover:text-ink'
                  }`}
                >
                  {val.toLocaleString('en-US')}
                </button>
              ))}
            </div>
          </div>

          <div className="space-y-2.5">
            <label className="gg-label" htmlFor="settings-active-goal">
              Daily active minutes goal
            </label>
            <input
              id="settings-active-goal"
              type="number"
              min={5}
              max={600}
              step={5}
              className="gg-input tabular-mono"
              value={minutesInput}
              onChange={(e) => setMinutesInput(e.target.value)}
            />
            <div className="flex flex-wrap gap-1.5">
              {ACTIVE_MINUTE_PRESETS.map((val) => (
                <button
                  key={val}
                  type="button"
                  onClick={() => setMinutesInput(String(val))}
                  className={`px-2.5 py-1 rounded-full text-[11px] font-semibold tabular-mono border transition-colors ${
                    Number(minutesInput) === val
                      ? 'bg-teal-soft text-teal border-teal-border'
                      : 'bg-subtle text-ink-secondary border-hairline hover:text-ink'
                  }`}
                >
                  {val}m
                </button>
              ))}
            </div>
          </div>
        </div>

        <div className="flex justify-end">
          <button type="submit" className="gg-btn-primary gg-btn-sm" disabled={savingGoals}>
            {savingGoals ? 'Saving…' : 'Save targets'}
          </button>
        </div>
      </form>

      {/* Appearance (this browser) */}
      <section className="gg-panel p-6 space-y-4">
        <div className="space-y-1">
          <h2 className="text-base font-bold text-ink">Appearance</h2>
          <p className="text-xs text-ink-secondary">
            Stored locally in this browser.
          </p>
        </div>

        <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
          <div className="text-sm font-semibold text-ink">Theme</div>
          <div className="inline-flex p-1 rounded-full bg-subtle border border-hairline self-start sm:self-auto">
            {([
              { key: 'system', label: 'System', icon: Monitor },
              { key: 'dark', label: 'Dark', icon: Moon },
              { key: 'light', label: 'Light', icon: Sun },
            ] as const).map(({ key, label, icon: Icon }) => {
              const active = themeMode === key;
              return (
                <button
                  key={key}
                  type="button"
                  onClick={() => onChangeThemeMode(key)}
                  className={`inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-full text-xs font-semibold transition-colors duration-150 ${
                    active ? 'bg-teal-soft text-teal' : 'text-ink-secondary hover:text-ink'
                  }`}
                >
                  <Icon size={13} />
                  <span>{label}</span>
                </button>
              );
            })}
          </div>
        </div>
      </section>

      {/* Account & Server */}
      <section className="gg-panel p-6 space-y-5">
        <div className="space-y-1">
          <h2 className="text-base font-bold text-ink">Account &amp; server</h2>
          <p className="text-xs text-ink-secondary">
            Manage your profile identity, connected homelab server, and session.
          </p>
        </div>

        <form className="space-y-4" onSubmit={handleSaveProfile} noValidate>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div>
              <label className="gg-label" htmlFor="settings-display-name">Display name</label>
              <input
                id="settings-display-name"
                className="gg-input"
                value={displayName}
                onChange={(e) => setDisplayName(e.target.value)}
                required
              />
            </div>
            <div>
              <label className="gg-label" htmlFor="settings-username">Username</label>
              <input
                id="settings-username"
                className="gg-input tabular-mono"
                value={username}
                onChange={(e) => setUsername(e.target.value)}
                required
                minLength={3}
              />
            </div>
          </div>
          <div className="flex justify-end">
            <button type="submit" className="gg-btn-secondary gg-btn-sm" disabled={savingProfile}>
              {savingProfile ? 'Saving…' : 'Save profile'}
            </button>
          </div>
        </form>

        <div className="border-t border-hairline/60 pt-4 space-y-3">
          <div className="flex items-start justify-between gap-4">
            <div className="flex items-start gap-2.5 min-w-0">
              <Server size={16} className="text-ink-muted shrink-0 mt-0.5" />
              <div className="min-w-0">
                <div className="text-sm font-semibold text-ink truncate">
                  {config?.serverName || 'GuildGain'}
                </div>
                <div className="text-xs text-ink-secondary tabular-mono truncate">
                  Auth mode: {config?.authMode ?? 'LOCAL_AND_OIDC'}
                </div>
              </div>
            </div>
            {me?.user.isAdmin && (
              <Link to="/admin" className="gg-btn-secondary gg-btn-sm shrink-0">
                Admin settings
              </Link>
            )}
          </div>

          <div className="flex flex-wrap items-center gap-2 pt-2">
            <a href={apkUrl} target="_blank" rel="noreferrer" className="gg-btn-secondary gg-btn-sm">
              <Download size={14} />
              <span>Download Android APK</span>
            </a>
            <button type="button" className="gg-btn-danger gg-btn-sm" onClick={onSignOut}>
              <LogOut size={14} />
              <span>Sign out</span>
            </button>
          </div>
        </div>
      </section>
    </div>
  );
};
