import React, { useEffect, useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { ChevronRight, Plus, RefreshCw } from 'lucide-react';
import {
  DEFAULT_USER_PREFERENCES,
  type ActivityLogItem,
  type CompetitionDetail,
  type CompetitionSummary,
  type GuildEvent,
  type GuildLeaderboardEntry,
  type GuildSummary,
  type MeResponse,
  type UserPreferences,
} from '../lib/api';
import {
  formatMetricValue,
  formatRelativeTime,
  formatSportLabel,
  formatTimeRemaining,
  formatTodayDate,
  formatWinCondition,
} from '../lib/format';
import {
  computeCompetitionStandingInsight,
  computeDailyHealthSummary,
} from '../lib/insights';
import { DailyHealthPanel } from '../components/DailyHealthPanel';
import {
  PunchCardDotGrid,
  type PunchCardCell,
} from '../components/ExpressiveVisuals';
import {
  GuildLeaderboardCard,
  type LeaderboardScope,
} from '../components/GuildLeaderboardCard';
import {
  HeadToHeadMatchupCard,
  ProportionalRaceTrack,
} from '../components/CompetitionVisuals';
import { DashboardSkeleton, LedgerRowSkeleton } from '../components/Skeleton';

interface DashboardPageProps {
  me: MeResponse | null;
  preferences?: UserPreferences;
  competitions: CompetitionSummary[];
  guilds: GuildSummary[];
  activities: ActivityLogItem[];
  loading: boolean;
  error: string | null;
  onRetry: () => Promise<void>;
  api: {
    getCompetitionDetail: (id: string) => Promise<CompetitionDetail>;
    getGuildFeed: (guildId: string) => Promise<{ events: GuildEvent[] }>;
    getGuildLeaderboard: (
      guildId: string,
      scope: LeaderboardScope,
    ) => Promise<{ entries: GuildLeaderboardEntry[] }>;
  };
  onQuickLog: (competitionId?: string | null) => void;
}

export const DashboardPage: React.FC<DashboardPageProps> = ({
  me,
  preferences = DEFAULT_USER_PREFERENCES,
  competitions,
  guilds,
  activities,
  loading,
  error,
  onRetry,
  api,
  onQuickLog,
}) => {
  const navigate = useNavigate();

  const activeComps = useMemo(
    () => competitions.filter((c) => c.status === 'ACTIVE'),
    [competitions],
  );

  const [selectedCompId, setSelectedCompId] = useState<string | null>(null);
  const featured = useMemo(
    () => activeComps.find((c) => c.id === selectedCompId) ?? activeComps[0] ?? null,
    [activeComps, selectedCompId],
  );
  const secondaryComps = useMemo(
    () => (featured ? activeComps.filter((c) => c.id !== featured.id) : []),
    [activeComps, featured],
  );

  const [featuredDetail, setFeaturedDetail] = useState<CompetitionDetail | null>(null);
  const [detailLoading, setDetailLoading] = useState(false);

  const [selectedGuildId, setSelectedGuildId] = useState<string | null>(null);
  const activeGuildId = useMemo(
    () => guilds.find((g) => g.id === selectedGuildId)?.id ?? guilds[0]?.id ?? null,
    [guilds, selectedGuildId],
  );

  const [guildScopeOverride, setGuildScopeOverride] = useState<LeaderboardScope | null>(null);
  const guildScope: LeaderboardScope = guildScopeOverride ?? preferences.defaultLeaderboardScope;
  const setGuildScope = setGuildScopeOverride;
  const [guildEntries, setGuildEntries] = useState<GuildLeaderboardEntry[]>([]);
  const [guildLbLoading, setGuildLbLoading] = useState(false);
  const [guildLbError, setGuildLbError] = useState<string | null>(null);
  const [guildFeed, setGuildFeed] = useState<GuildEvent[]>([]);

  const healthSummary = useMemo(
    () => computeDailyHealthSummary(activities, new Date(), preferences.weekStartsOn),
    [activities, preferences.weekStartsOn],
  );

  useEffect(() => {
    if (!featured) {
      setFeaturedDetail(null);
      return;
    }
    let active = true;
    setDetailLoading(true);
    api
      .getCompetitionDetail(featured.id)
      .then((d) => {
        if (active) setFeaturedDetail(d);
      })
      .catch(() => {
        if (active) setFeaturedDetail(null);
      })
      .finally(() => {
        if (active) setDetailLoading(false);
      });
    return () => {
      active = false;
    };
  }, [featured?.id, api]);

  useEffect(() => {
    if (!activeGuildId) {
      setGuildEntries([]);
      setGuildFeed([]);
      setGuildLbError(null);
      return;
    }
    let active = true;
    setGuildLbLoading(true);
    setGuildLbError(null);
    Promise.all([
      api.getGuildLeaderboard(activeGuildId, guildScope),
      api.getGuildFeed(activeGuildId),
    ])
      .then(([lbRes, feedRes]) => {
        if (!active) return;
        setGuildEntries(lbRes.entries);
        setGuildFeed(feedRes.events.slice(0, 4));
      })
      .catch((err) => {
        if (!active) return;
        setGuildLbError(err instanceof Error ? err.message : 'Unable to load guild standings.');
      })
      .finally(() => {
        if (active) setGuildLbLoading(false);
      });
    return () => {
      active = false;
    };
  }, [activeGuildId, guildScope, api]);

  const standingInsight = useMemo(
    () =>
      featured
        ? computeCompetitionStandingInsight(
            featured,
            featuredDetail && featuredDetail.id === featured.id ? featuredDetail : null,
            me?.user.id,
            new Date(),
            preferences.unitSystem,
          )
        : null,
    [featured, featuredDetail, me?.user.id, preferences.unitSystem],
  );

  if (loading && !me) {
    return <DashboardSkeleton />;
  }

  return (
    <div className="space-y-6">
      {/* Compact GuildGain Arena Header */}
      <header className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4 pb-2">
        <div className="space-y-1">
          <div className="text-xs font-medium text-ink-muted">{formatTodayDate()}</div>
          <div className="flex flex-wrap items-center gap-3">
            <h1 className="text-2xl sm:text-3xl font-extrabold tracking-tight text-ink">
              {me?.user.displayName ? `Hey, ${me.user.displayName.split(' ')[0]}` : 'Today'}
            </h1>
            {me && (
              <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-surface border border-hairline/70 text-xs font-semibold tabular-mono text-ink">
                L{me.levelProgress.level} ·{' '}
                <span className="text-amber">{me.user.totalXp.toLocaleString()} XP</span> ·{' '}
                <span className="text-ink-secondary">{me.user.currentStreak}d streak</span>
              </span>
            )}
          </div>
        </div>

        <div className="flex items-center gap-2">
          <button
            type="button"
            className="gg-btn-primary"
            onClick={() => onQuickLog(featured?.id ?? null)}
          >
            <Plus size={15} />
            <span>Log progress</span>
          </button>
          <button
            type="button"
            className="gg-btn-secondary"
            onClick={() => navigate('/competitions?new=1')}
          >
            New challenge
          </button>
        </div>
      </header>

      {error && (
        <div className="gg-error-banner flex items-center justify-between gap-4" role="alert">
          <span>{error}</span>
          <button type="button" className="gg-btn-secondary gg-btn-sm" onClick={() => void onRetry()}>
            <RefreshCw size={13} />
            Retry
          </button>
        </div>
      )}

      {/* Asymmetric 65% / 35% Split */}
      <div className="grid grid-cols-1 lg:grid-cols-[minmax(0,65fr)_minmax(0,35fr)] gap-6 items-start">
        {/* Left 65%: Featured Challenge Stage + 2x2 Daily Pulse + Weekly Rhythm + Other Active */}
        <div className="space-y-6 min-w-0">
          {featured ? (
            <section className="gg-panel overflow-hidden" aria-label="Featured active competition">
              {/* Bold colored top accent stripe */}
              <div
                className="h-1 w-full"
                style={{
                  backgroundColor:
                    featured.myRank === 1 && featured.participantCount >= 2
                      ? 'var(--accent-amber-arc)'
                      : featured.winCondition === 'DAILY_QUOTA_STREAK' ||
                          featured.winCondition === 'LAST_STANDING'
                        ? 'var(--cap-coral-ink)'
                        : 'var(--accent-teal-arc)',
                }}
              />
              {activeComps.length > 1 && (
                <div className="px-5 py-2.5 border-b border-hairline flex items-center gap-1.5 overflow-x-auto">
                  {activeComps.map((c) => {
                    const selected = c.id === featured.id;
                    return (
                      <button
                        key={c.id}
                        type="button"
                        onClick={() => setSelectedCompId(c.id)}
                        className={`px-2.5 py-1 text-xs font-medium rounded-sm transition-colors duration-150 ease-out whitespace-nowrap ${
                          selected
                            ? 'bg-teal-soft text-teal'
                            : 'text-ink-secondary hover:bg-subtle hover:text-ink'
                        }`}
                      >
                        {c.name}
                      </button>
                    );
                  })}
                </div>
              )}

              <div className="p-6 space-y-5">
                <div className="flex flex-wrap items-start justify-between gap-3">
                  <div className="space-y-1.5 min-w-0">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="gg-chip">{formatSportLabel(featured.sportCategory)}</span>
                      <span className="text-xs text-ink-muted">
                        {formatWinCondition(featured.winCondition)}
                      </span>
                      {featured.guildName && (
                        <span className="text-xs text-ink-muted">· {featured.guildName}</span>
                      )}
                    </div>
                    <h2 className="text-xl font-bold tracking-tight text-ink">
                      {featured.name}
                    </h2>
                    {standingInsight && (
                      <p className="text-sm font-medium text-teal">{standingInsight.headline}</p>
                    )}
                  </div>

                  <div className="flex flex-col items-end gap-1 shrink-0">
                    <span className="gg-xp-chip">{featured.calculatedXpPool} XP pool</span>
                    <span className="text-xs tabular-mono text-ink-muted">
                      {formatTimeRemaining(featured.endTime)}
                    </span>
                  </div>
                </div>

                {/* Single Hero Visual Anchor: 1v1 Matchup Stage or Group Progress Ring */}
                {(() => {
                  const matchingDetail =
                    featuredDetail && featuredDetail.id === featured.id ? featuredDetail : null;
                  const h2h =
                    matchingDetail?.analytics?.mode === 'HEAD_TO_HEAD'
                      ? matchingDetail.analytics.headToHead
                      : null;

                  if (matchingDetail && matchingDetail.analytics && h2h) {
                    return (
                      <HeadToHeadMatchupCard
                        competition={matchingDetail}
                        analytics={matchingDetail.analytics}
                        h2h={h2h}
                        currentUserId={me?.user.id}
                        compact
                        actions={
                          <>
                            <button
                              type="button"
                              className="gg-btn-primary gg-btn-sm"
                              onClick={() => onQuickLog(featured.id)}
                            >
                              <Plus size={14} />
                              Log progress
                            </button>
                            <button
                              type="button"
                              className="gg-btn-secondary gg-btn-sm"
                              onClick={() => navigate(`/competitions/${featured.id}`)}
                            >
                              Full matchup
                              <ChevronRight size={14} />
                            </button>
                          </>
                        }
                      />
                    );
                  }

                  const denom = featured.targetValue ?? Math.max(1, featured.leaderValue);
                  const progress = Math.min(1, featured.myCurrentValue / denom);
                  const isFirst = featured.myRank === 1;
                  const isDailyRule =
                    featured.winCondition === 'DAILY_QUOTA_STREAK' ||
                    featured.winCondition === 'LAST_STANDING';
                  const punchCells: PunchCardCell[] = (() => {
                    if (!isDailyRule) return [];
                    const series = matchingDetail?.analytics?.dailySeries ?? [];
                    const todayIso = new Date().toISOString().slice(0, 10);
                    if (series.length === 0) {
                      const cpNum = matchingDetail?.currentPeriod?.periodNumber ?? 1;
                      const metToday =
                        (matchingDetail?.currentPeriod?.myValue ?? 0) >=
                        (matchingDetail?.currentPeriod?.effectiveTarget ?? 1);
                      return Array.from({ length: 14 }, (_, i) => ({
                        key: `d-${i + 1}`,
                        state:
                          i + 1 === cpNum
                            ? metToday
                              ? 'TODAY_ACTIVE'
                              : 'TODAY_PENDING'
                            : 'EMPTY',
                      }));
                    }
                    return series.slice(-21).map((pt) => {
                      const myVal = me?.user.id ? (pt.values[me.user.id] ?? 0) : 0;
                      const target = pt.dailyTarget ?? 0;
                      const met = myVal > 0 && (target <= 0 || myVal >= target);
                      const isToday = pt.dateKey === todayIso;
                      return {
                        key: pt.dateKey,
                        state: isToday
                          ? met
                            ? 'TODAY_ACTIVE'
                            : 'TODAY_PENDING'
                          : met
                            ? 'CLEARED'
                            : 'EMPTY',
                      };
                    });
                  })();

                  const playerCount = Math.max(
                    featured.participantCount,
                    matchingDetail?.participants.length ?? 0,
                    featured.joined ? 1 : 0,
                  );
                  const stripeColor =
                    isFirst && playerCount >= 2
                      ? 'var(--accent-amber-arc)'
                      : isDailyRule
                        ? 'var(--cap-coral-ink)'
                        : 'var(--accent-teal-arc)';

                  return (
                    <>
                      <div className="space-y-3">
                        <div className="flex items-end justify-between gap-4 flex-wrap">
                          <div className="space-y-1">
                            <div className="flex items-baseline flex-wrap gap-x-2">
                              <span className="text-3xl font-extrabold tabular-mono tracking-tight text-ink">
                                {formatMetricValue(featured.myCurrentValue, featured.metricType, featured.unitLabel)}
                              </span>
                              {featured.targetValue && (
                                <span className="text-sm tabular-mono text-ink-muted">
                                  / {formatMetricValue(featured.targetValue, featured.metricType, featured.unitLabel)}
                                </span>
                              )}
                            </div>
                            <p className="text-xs text-ink-secondary tabular-mono">
                              {playerCount === 1 ? '1 player' : `${playerCount} players`} · Leader at{' '}
                              {formatMetricValue(featured.leaderValue, featured.metricType, featured.unitLabel)}
                            </p>
                          </div>

                          <span
                            className="px-3 py-1 rounded-full text-xs font-bold tabular-mono"
                            style={{
                              backgroundColor: `color-mix(in srgb, ${stripeColor} 16%, transparent)`,
                              color: stripeColor,
                            }}
                          >
                            {Math.round(progress * 100)}%
                          </span>
                        </div>

                        <div className="h-2 w-full rounded-full bg-hover overflow-hidden">
                          <div
                            className="h-full rounded-full transition-[width] duration-200 ease-out"
                            style={{
                              width: `${progress > 0 ? Math.max(3, Math.round(progress * 100)) : 0}%`,
                              backgroundColor: stripeColor,
                            }}
                          />
                        </div>

                        <div className="flex flex-wrap items-center gap-2 pt-1">
                          <button
                            type="button"
                            className="gg-btn-primary gg-btn-sm"
                            onClick={() => onQuickLog(featured.id)}
                          >
                            <Plus size={14} />
                            Log {featured.unitLabel ?? 'progress'}
                          </button>
                          <button
                            type="button"
                            className="gg-btn-secondary gg-btn-sm"
                            onClick={() => navigate(`/competitions/${featured.id}`)}
                          >
                            Standings
                            <ChevronRight size={14} />
                          </button>
                        </div>
                      </div>

                      {isDailyRule && punchCells.length > 0 && (
                        <div className="rounded-[18px] bg-subtle p-4">
                          <PunchCardDotGrid
                            cells={punchCells}
                            columns={7}
                            title={matchingDetail?.currentPeriod?.label ?? 'Daily rhythm'}
                            summaryLabel={standingInsight?.secondaryMetricValue ?? undefined}
                          />
                        </div>
                      )}

                      {/* Rule-Aware Tonal Stat Pills */}
                      {standingInsight && (
                        <div className="grid grid-cols-1 sm:grid-cols-3 gap-2.5">
                          <div className="rounded-[16px] bg-subtle px-3.5 py-2.5 space-y-0.5">
                            <div className="text-[11px] font-medium text-ink-muted">Standing</div>
                            <div className="text-xs tabular-mono font-semibold text-ink truncate">
                              {standingInsight.gapLabel}
                            </div>
                          </div>
                          {standingInsight.secondaryMetricTitle && standingInsight.secondaryMetricValue && (
                            <div className="rounded-[16px] bg-subtle px-3.5 py-2.5 space-y-0.5">
                              <div className="text-[11px] font-medium text-ink-muted">
                                {standingInsight.secondaryMetricTitle}
                              </div>
                              <div className="text-xs tabular-mono font-semibold text-ink truncate">
                                {standingInsight.secondaryMetricValue}
                              </div>
                            </div>
                          )}
                          <div className="rounded-[16px] bg-subtle px-3.5 py-2.5 space-y-0.5">
                            <div className="text-[11px] font-medium text-ink-muted">Payout</div>
                            <div
                              className={`text-xs tabular-mono font-semibold truncate ${
                                standingInsight.inPayoutZone && standingInsight.projectedXp > 0
                                  ? 'text-amber'
                                  : 'text-ink-secondary'
                              }`}
                            >
                              {standingInsight.payoutLabel}
                            </div>
                          </div>
                        </div>
                      )}

                      {/* Live Proportional Finish-Line Race Track */}
                      <div className="pt-2 border-t border-hairline">
                        {detailLoading && !featuredDetail ? (
                          <LedgerRowSkeleton count={3} />
                        ) : matchingDetail ? (
                          <ProportionalRaceTrack
                            participants={matchingDetail.participants}
                            metricType={matchingDetail.metricType}
                            targetValue={matchingDetail.targetValue}
                            unitLabel={matchingDetail.unitLabel}
                            currentUserId={me?.user.id}
                            elapsedPct={matchingDetail.analytics?.timeProgress.elapsedPct}
                            dayLabel={matchingDetail.analytics?.timeProgress.dayLabel}
                            maxMarkers={5}
                          />
                        ) : (
                          <p className="text-xs text-ink-muted py-2">
                            Open standings to inspect full participant pace.
                          </p>
                        )}
                      </div>
                    </>
                  );
                })()}
              </div>
            </section>
          ) : (
            <section className="gg-panel p-6 space-y-3">
              <h2 className="text-base font-semibold text-ink">No active competitions</h2>
              <p className="text-sm text-ink-secondary max-w-md">
                Start one of the built-in running, walking, strength, or cardio presets to begin tracking guild standings and XP.
              </p>
              <div className="pt-1">
                <button
                  type="button"
                  className="gg-btn-primary gg-btn-sm"
                  onClick={() => navigate('/competitions')}
                >
                  Browse presets
                </button>
              </div>
            </section>
          )}

          {/* Google Health Daily Insights */}
          <DailyHealthPanel summary={healthSummary} preferences={preferences} />

          {/* Secondary Active Competitions Ledger with live standing & mini progress */}
          {secondaryComps.length > 0 && (
            <section className="gg-panel overflow-hidden" aria-label="Other active competitions">
              <div className="px-5 py-3 border-b border-hairline flex items-center justify-between">
                <h3 className="text-xs font-medium uppercase tracking-[0.06em] text-ink-muted">
                  Other active ({secondaryComps.length})
                </h3>
                <button
                  type="button"
                  className="text-xs text-teal hover:underline font-medium"
                  onClick={() => navigate('/competitions')}
                >
                  All competitions
                </button>
              </div>
              <div className="divide-y divide-hairline">
                {secondaryComps.map((comp) => {
                  const denom = comp.targetValue ?? Math.max(1, comp.leaderValue);
                  const pct = Math.max(comp.myCurrentValue > 0 ? 3 : 0, Math.min(100, (comp.myCurrentValue / denom) * 100));
                  const gap = Math.max(0, comp.leaderValue - comp.myCurrentValue);
                  const isFirst = comp.myRank === 1;
                  return (
                    <button
                      key={comp.id}
                      type="button"
                      onClick={() => navigate(`/competitions/${comp.id}`)}
                      className="w-full px-5 py-3.5 flex items-center justify-between gap-4 text-left hover:bg-hover transition-colors duration-150 ease-out"
                    >
                      <div className="min-w-0 flex-1 space-y-1.5">
                        <div className="flex items-baseline justify-between gap-2">
                          <span className="text-sm font-medium text-ink truncate">{comp.name}</span>
                          <span className="text-xs tabular-mono text-ink-muted shrink-0">
                            {formatTimeRemaining(comp.endTime)}
                          </span>
                        </div>
                        <div className="h-1 w-full rounded-full bg-subtle overflow-hidden">
                          <div
                            className="h-full rounded-full transition-[width] duration-200 ease-out"
                            style={{
                              width: `${pct}%`,
                              backgroundColor: isFirst ? 'var(--accent-amber-arc)' : 'var(--accent-teal-arc)',
                            }}
                          />
                        </div>
                        <div className="flex items-center justify-between gap-2 text-xs tabular-mono">
                          <span className="text-ink-muted">
                            {formatSportLabel(comp.sportCategory)} · {formatMetricValue(comp.myCurrentValue, comp.metricType, comp.unitLabel)}
                          </span>
                          <span className={isFirst ? 'text-amber font-medium' : 'text-ink-secondary'}>
                            {isFirst
                              ? '#1 · Leading'
                              : comp.myRank
                                ? `#${comp.myRank} · -${formatMetricValue(gap, comp.metricType, comp.unitLabel)}`
                                : 'Open'}
                          </span>
                        </div>
                      </div>
                      <ChevronRight size={14} className="text-ink-muted shrink-0" />
                    </button>
                  );
                })}
              </div>
            </section>
          )}
        </div>

        {/* Right 35%: Active Guild Leaderboard + Level Progress + Recent Logs + Guild Feed */}
        <aside className="space-y-6 min-w-0">
          <GuildLeaderboardCard
            guilds={guilds}
            selectedGuildId={activeGuildId}
            onSelectGuild={setSelectedGuildId}
            scope={guildScope}
            onSelectScope={setGuildScope}
            entries={guildEntries}
            loading={guildLbLoading}
            error={guildLbError}
            currentUserId={me?.user.id}
            onOpenGuild={(id) => navigate(`/guilds/${id}`)}
            onOpenGuildsList={() => navigate('/guilds')}
          />

          {/* Level Progress & Streak */}
          <section className="gg-panel p-5 space-y-3.5">
            <div className="flex items-baseline justify-between gap-2">
              <span className="text-xs font-medium uppercase tracking-[0.06em] text-ink-muted">
                Level progress
              </span>
              <span className="text-xs tabular-mono text-amber font-medium">
                Level {me?.levelProgress.level ?? 1}
              </span>
            </div>
            <div className="space-y-2">
              <div className="h-1.5 w-full rounded-full bg-subtle overflow-hidden">
                <div
                  className="h-full rounded-full bg-teal transition-[width] duration-200 ease-out"
                  style={{ width: `${Math.round((me?.levelProgress.progress ?? 0) * 100)}%` }}
                />
              </div>
              <div className="flex items-center justify-between text-xs tabular-mono text-ink-secondary">
                <span>{me?.levelProgress.xpIntoCurrentLevel ?? 0} XP</span>
                <span>{me?.levelProgress.xpForNextLevel ?? 100} XP target</span>
              </div>
            </div>
            <div className="pt-3 border-t border-hairline flex items-center justify-between gap-2 text-xs">
              <span className="text-ink-secondary">Active streak</span>
              <span className="tabular-mono text-ink font-medium">
                {me?.user.currentStreak ?? 0}d · best {me?.user.longestStreak ?? 0}d
              </span>
            </div>
          </section>

          {/* Recent Logs Ledger */}
          <section className="gg-panel overflow-hidden">
            <div className="px-5 py-3 border-b border-hairline flex items-center justify-between">
              <h3 className="text-xs font-medium uppercase tracking-[0.06em] text-ink-muted">
                Recent logs
              </h3>
              <button
                type="button"
                className="text-xs text-teal hover:underline font-medium"
                onClick={() => onQuickLog(null)}
              >
                + Log
              </button>
            </div>
            {activities.length === 0 ? (
              <div className="px-5 py-6 space-y-2">
                <p className="text-sm text-ink-secondary">No workouts logged yet.</p>
                <button
                  type="button"
                  className="gg-btn-subtle gg-btn-sm"
                  onClick={() => onQuickLog(null)}
                >
                  Log workout
                </button>
              </div>
            ) : (
              <div className="divide-y divide-hairline">
                {activities.slice(0, 5).map((a) => (
                  <div key={a.id} className="px-5 py-3 flex items-center justify-between gap-3">
                    <div className="min-w-0">
                      <div className="text-sm font-medium tabular-mono text-ink truncate">
                        {formatMetricValue(a.value, a.metricType)}
                      </div>
                      <div className="text-xs text-ink-muted">
                        {a.source === 'HEALTH_CONNECT' ? 'Health Connect' : 'Manual log'}
                      </div>
                    </div>
                    <span className="text-xs tabular-mono text-ink-muted shrink-0">
                      {formatRelativeTime(a.recordedAt)}
                    </span>
                  </div>
                ))}
              </div>
            )}
          </section>

          {/* Guild Activity Feed */}
          {guilds.length > 0 && (
            <section className="gg-panel overflow-hidden">
              <div className="px-5 py-3 border-b border-hairline flex items-center justify-between">
                <h3 className="text-xs font-medium uppercase tracking-[0.06em] text-ink-muted">
                  Guild activity
                </h3>
                <button
                  type="button"
                  className="text-xs text-teal hover:underline font-medium"
                  onClick={() => navigate(activeGuildId ? `/guilds/${activeGuildId}` : '/guilds')}
                >
                  Open
                </button>
              </div>
              {guildFeed.length === 0 ? (
                <div className="px-5 py-5 text-xs text-ink-secondary">
                  No guild events recorded yet.
                </div>
              ) : (
                <div className="divide-y divide-hairline">
                  {guildFeed.map((ev) => (
                    <div key={ev.id} className="px-5 py-3 space-y-0.5">
                      <div className="text-xs text-ink leading-snug">{ev.summary}</div>
                      <div className="text-xs tabular-mono text-ink-muted">
                        {formatRelativeTime(ev.createdAt)}
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </section>
          )}
        </aside>
      </div>
    </div>
  );
};
