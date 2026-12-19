import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import {
  createApiClient,
  DEFAULT_USER_PREFERENCES,
  type ActivityLogItem,
  type CompetitionSummary,
  type CompetitionTemplate,
  type FriendsResponse,
  type GuildSummary,
  type MeResponse,
  type UserPreferences,
  type UserPreferencesPatch,
  type XpLedgerEntry,
} from './lib/api';
import { AuthProvider, useAuth } from './lib/auth';
import { Layout } from './components/Layout';
import { LogActivityModal } from './components/LogActivityModal';
import { AdminSettingsPage } from './pages/AdminSettingsPage';
import { AuthCallbackPage } from './pages/AuthCallbackPage';
import { CompetitionDetailPage } from './pages/CompetitionDetailPage';
import { CompetitionsPage } from './pages/CompetitionsPage';
import { DashboardPage } from './pages/DashboardPage';
import { GuildDetailPage } from './pages/GuildDetailPage';
import { GuildsPage } from './pages/GuildsPage';
import { JoinGuildPage } from './pages/JoinGuildPage';
import { LoginPage } from './pages/LoginPage';
import { ProfilePage } from './pages/ProfilePage';
import { SettingsPage, type ThemeMode } from './pages/SettingsPage';
import { SetupPage } from './pages/SetupPage';

const THEME_KEY = 'guildgain_theme';
const THEME_MODE_KEY = 'guildgain_theme_mode';
const USER_PREFS_KEY = 'guildgain_user_prefs';

function loadInitialThemeMode(): ThemeMode {
  const savedMode = localStorage.getItem(THEME_MODE_KEY);
  if (savedMode === 'system' || savedMode === 'dark' || savedMode === 'light') {
    return savedMode;
  }
  const legacy = localStorage.getItem(THEME_KEY);
  if (legacy === 'light' || legacy === 'dark') {
    return legacy;
  }
  return 'dark';
}

function loadCachedPrefs(): UserPreferences {
  try {
    const raw = localStorage.getItem(USER_PREFS_KEY);
    if (!raw) return { ...DEFAULT_USER_PREFERENCES };
    const parsed = JSON.parse(raw) as Partial<UserPreferences>;
    return {
      weekStartsOn: parsed.weekStartsOn === 'SUNDAY' ? 'SUNDAY' : 'MONDAY',
      unitSystem: parsed.unitSystem === 'IMPERIAL' ? 'IMPERIAL' : 'METRIC',
      dailyStepsGoal:
        typeof parsed.dailyStepsGoal === 'number' && parsed.dailyStepsGoal >= 1000
          ? parsed.dailyStepsGoal
          : DEFAULT_USER_PREFERENCES.dailyStepsGoal,
      dailyActiveMinutesGoal:
        typeof parsed.dailyActiveMinutesGoal === 'number' && parsed.dailyActiveMinutesGoal >= 5
          ? parsed.dailyActiveMinutesGoal
          : DEFAULT_USER_PREFERENCES.dailyActiveMinutesGoal,
      defaultLeaderboardScope:
        parsed.defaultLeaderboardScope === 'all_time' || parsed.defaultLeaderboardScope === 'streaks'
          ? parsed.defaultLeaderboardScope
          : 'monthly',
    };
  } catch {
    return { ...DEFAULT_USER_PREFERENCES };
  }
}

const AppRoutes: React.FC = () => {
  const { accessToken, isAuthenticated, isReady, config, refreshTokens, signOut } = useAuth();
  const tokenRef = useRef<string | null>(accessToken);
  tokenRef.current = accessToken;

  const [themeMode, setThemeMode] = useState<ThemeMode>(() => loadInitialThemeMode());
  const [systemPrefersDark, setSystemPrefersDark] = useState<boolean>(() =>
    typeof window !== 'undefined' && typeof window.matchMedia === 'function'
      ? window.matchMedia('(prefers-color-scheme: dark)').matches
      : true,
  );

  useEffect(() => {
    if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') return;
    const mq = window.matchMedia('(prefers-color-scheme: dark)');
    const handler = (e: MediaQueryListEvent) => setSystemPrefersDark(e.matches);
    mq.addEventListener('change', handler);
    return () => mq.removeEventListener('change', handler);
  }, []);

  const theme: 'dark' | 'light' =
    themeMode === 'system' ? (systemPrefersDark ? 'dark' : 'light') : themeMode;

  useEffect(() => {
    document.documentElement.setAttribute('data-theme', theme);
    localStorage.setItem(THEME_MODE_KEY, themeMode);
    localStorage.setItem(THEME_KEY, theme);
  }, [theme, themeMode]);

  const toggleTheme = useCallback(() => {
    setThemeMode((prev) => {
      const effective = prev === 'system' ? (systemPrefersDark ? 'dark' : 'light') : prev;
      return effective === 'dark' ? 'light' : 'dark';
    });
  }, [systemPrefersDark]);

  const api = useMemo(
    () => createApiClient(() => tokenRef.current, refreshTokens, signOut),
    [refreshTokens, signOut],
  );

  const [me, setMe] = useState<MeResponse | null>(null);
  const [cachedPrefs, setCachedPrefs] = useState<UserPreferences>(() => loadCachedPrefs());
  const [competitions, setCompetitions] = useState<CompetitionSummary[]>([]);
  const [templates, setTemplates] = useState<CompetitionTemplate[]>([]);
  const [guilds, setGuilds] = useState<GuildSummary[]>([]);
  const [friends, setFriends] = useState<FriendsResponse>({ accepted: [], incoming: [], outgoing: [] });
  const [activities, setActivities] = useState<ActivityLogItem[]>([]);
  const [xpHistory, setXpHistory] = useState<XpLedgerEntry[]>([]);
  const [isInitialLoading, setIsInitialLoading] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [showQuickLog, setShowQuickLog] = useState(false);
  const [quickLogCompId, setQuickLogCompId] = useState<string | null>(null);
  const hasLoadedOnce = useRef(false);

  const userPreferences: UserPreferences = me?.user.preferences ?? cachedPrefs;

  const handleUpdatePreferences = useCallback(
    async (patch: UserPreferencesPatch) => {
      const previous = me?.user.preferences ?? cachedPrefs;
      const optimistic: UserPreferences = { ...previous, ...patch };
      setCachedPrefs(optimistic);
      localStorage.setItem(USER_PREFS_KEY, JSON.stringify(optimistic));
      setMe((prev) =>
        prev ? { ...prev, user: { ...prev.user, preferences: optimistic } } : prev,
      );
      try {
        const res = await api.updatePreferences(patch);
        setCachedPrefs(res.preferences);
        localStorage.setItem(USER_PREFS_KEY, JSON.stringify(res.preferences));
        setMe((prev) =>
          prev ? { ...prev, user: { ...prev.user, preferences: res.preferences } } : prev,
        );
      } catch (err) {
        setCachedPrefs(previous);
        localStorage.setItem(USER_PREFS_KEY, JSON.stringify(previous));
        setMe((prev) =>
          prev ? { ...prev, user: { ...prev.user, preferences: previous } } : prev,
        );
        throw err;
      }
    },
    [api, cachedPrefs, me?.user.preferences],
  );

  const refreshAll = useCallback(async () => {
    if (!tokenRef.current) return;
    if (!hasLoadedOnce.current) {
      setIsInitialLoading(true);
    }
    setLoadError(null);
    try {
      const [meRes, compsRes, tmplRes, guildsRes, friendsRes, actRes, xpRes] = await Promise.all([
        api.getMe(),
        api.getCompetitions(),
        api.getTemplates(),
        api.getGuilds(),
        api.getFriends(),
        api.getMyActivities(150),
        api.getXpHistory(30),
      ]);
      setMe(meRes);
      if (meRes.user.preferences) {
        setCachedPrefs(meRes.user.preferences);
        localStorage.setItem(USER_PREFS_KEY, JSON.stringify(meRes.user.preferences));
      }
      setCompetitions(compsRes.competitions);
      setTemplates(tmplRes.templates);
      setGuilds(guildsRes.guilds);
      setFriends(friendsRes);
      setActivities(actRes.activities);
      setXpHistory(xpRes.entries);
      hasLoadedOnce.current = true;
    } catch (err) {
      setLoadError(err instanceof Error ? err.message : 'Unable to reach GuildGain API.');
    } finally {
      setIsInitialLoading(false);
    }
  }, [api]);

  useEffect(() => {
    if (isAuthenticated) {
      void refreshAll();
    } else {
      hasLoadedOnce.current = false;
      setMe(null);
      setLoadError(null);
      setIsInitialLoading(false);
    }
  }, [isAuthenticated, refreshAll]);

  const openQuickLog = useCallback((competitionId?: string | null) => {
    setQuickLogCompId(competitionId ?? null);
    setShowQuickLog(true);
  }, []);

  const quickLogComp = useMemo(
    () => (quickLogCompId ? competitions.find((c) => c.id === quickLogCompId) ?? null : null),
    [quickLogCompId, competitions],
  );

  if (!isReady) {
    return (
      <div className="min-h-screen bg-canvas text-ink-secondary flex items-center justify-center text-sm tabular-mono">
        Loading GuildGain…
      </div>
    );
  }

  return (
    <>
      <Routes>
        <Route
          path="/setup"
          element={<SetupPage theme={theme} onToggleTheme={toggleTheme} />}
        />
        <Route
          path="/login"
          element={
            config?.setupRequired ? (
              <Navigate to="/setup" replace />
            ) : isAuthenticated ? (
              <Navigate to="/" replace />
            ) : (
              <LoginPage theme={theme} onToggleTheme={toggleTheme} />
            )
          }
        />
        <Route path="/auth/callback" element={<AuthCallbackPage />} />
        <Route
          path="/join/:inviteCode"
          element={
            <JoinGuildPage
              theme={theme}
              onToggleTheme={toggleTheme}
              joinGuild={api.joinGuild}
              onGlobalRefresh={refreshAll}
            />
          }
        />
        <Route
          path="/"
          element={
            config?.setupRequired ? (
              <Navigate to="/setup" replace />
            ) : isAuthenticated ? (
              <Layout
                theme={theme}
                isAdmin={Boolean(me?.user.isAdmin)}
                onToggleTheme={toggleTheme}
                onQuickLog={() => openQuickLog(null)}
                onSignOut={signOut}
              />
            ) : (
              <LoginPage theme={theme} onToggleTheme={toggleTheme} />
            )
          }
        >
          <Route
            index
            element={
              <DashboardPage
                me={me}
                preferences={userPreferences}
                competitions={competitions}
                guilds={guilds}
                activities={activities}
                loading={isInitialLoading}
                error={loadError}
                onRetry={refreshAll}
                api={api}
                onQuickLog={openQuickLog}
              />
            }
          />
          <Route
            path="competitions"
            element={
              <CompetitionsPage
                competitions={competitions}
                templates={templates}
                guilds={guilds}
                weekStartsOn={userPreferences.weekStartsOn}
                onRefresh={refreshAll}
                api={api}
              />
            }
          />
          <Route
            path="competitions/:id"
            element={
              <CompetitionDetailPage
                api={api}
                onGlobalRefresh={refreshAll}
                currentUserId={me?.user.id}
              />
            }
          />
          <Route
            path="guilds"
            element={
              <GuildsPage
                guilds={guilds}
                friends={friends}
                onRefresh={refreshAll}
                api={api}
              />
            }
          />
          <Route
            path="guilds/:id"
            element={<GuildDetailPage api={api} onGlobalRefresh={refreshAll} />}
          />
          <Route
            path="profile"
            element={
              <ProfilePage
                me={me}
                preferences={userPreferences}
                xpHistory={xpHistory}
                activities={activities}
                onSignOut={signOut}
                onRefresh={refreshAll}
                api={api}
              />
            }
          />
          <Route
            path="settings"
            element={
              <SettingsPage
                me={me}
                preferences={userPreferences}
                themeMode={themeMode}
                onChangeThemeMode={setThemeMode}
                onUpdatePreferences={handleUpdatePreferences}
                onSignOut={signOut}
                onRefresh={refreshAll}
                api={api}
              />
            }
          />
          <Route
            path="admin"
            element={
              me?.user.isAdmin ? (
                <AdminSettingsPage api={api} />
              ) : (
                <Navigate to="/" replace />
              )
            }
          />
        </Route>
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>

      {showQuickLog && (
        <LogActivityModal
          competitionId={quickLogCompId}
          unitSystem={userPreferences.unitSystem}
          defaultTab={
            quickLogComp?.metricType === 'REPS'
              ? 'reps'
              : quickLogComp?.metricType === 'DURATION_SECONDS'
                ? 'duration'
                : quickLogComp?.metricType === 'VOLUME_KG'
                  ? 'strength'
                  : quickLogComp
                    ? 'general'
                    : 'strength'
          }
          defaultMetricType={quickLogComp?.metricType}
          defaultExerciseName={quickLogComp?.rulesConfig?.exerciseFilter}
          defaultValue={
            quickLogComp?.currentPeriod
              ? Math.max(1, quickLogComp.currentPeriod.effectiveTarget - quickLogComp.currentPeriod.myValue)
              : undefined
          }
          onClose={() => setShowQuickLog(false)}
          onSubmit={async (payload) => {
            await api.logManualActivity(payload);
            await refreshAll();
          }}
        />
      )}
    </>
  );
};

export const App: React.FC = () => (
  <AuthProvider>
    <BrowserRouter>
      <AppRoutes />
    </BrowserRouter>
  </AuthProvider>
);
