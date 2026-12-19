import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import {
  createApiClient,
  type ActivityLogItem,
  type CompetitionSummary,
  type CompetitionTemplate,
  type FriendsResponse,
  type GuildSummary,
  type MeResponse,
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
import { SetupPage } from './pages/SetupPage';

const THEME_KEY = 'guildgain_theme';

const AppRoutes: React.FC = () => {
  const { accessToken, isAuthenticated, isReady, config, refreshTokens, signOut } = useAuth();
  const tokenRef = useRef<string | null>(accessToken);
  tokenRef.current = accessToken;

  const [theme, setTheme] = useState<'dark' | 'light'>(() => {
    const saved = localStorage.getItem(THEME_KEY);
    return saved === 'light' ? 'light' : 'dark';
  });

  useEffect(() => {
    document.documentElement.setAttribute('data-theme', theme);
    localStorage.setItem(THEME_KEY, theme);
  }, [theme]);

  const toggleTheme = useCallback(() => {
    setTheme((prev) => (prev === 'dark' ? 'light' : 'dark'));
  }, []);

  const api = useMemo(
    () => createApiClient(() => tokenRef.current, refreshTokens, signOut),
    [refreshTokens, signOut],
  );

  const [me, setMe] = useState<MeResponse | null>(null);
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
                xpHistory={xpHistory}
                activities={activities}
                theme={theme}
                onToggleTheme={toggleTheme}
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
