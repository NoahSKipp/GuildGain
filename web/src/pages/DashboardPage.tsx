import React, { useEffect, useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { ChevronRight, Plus, RefreshCw } from 'lucide-react';
import type {
  ActivityLogItem,
  CompetitionDetail,
  CompetitionSummary,
  GuildEvent,
  GuildSummary,
  MeResponse,
} from '../lib/api';
import {
  formatMetricValue,
  formatRelativeTime,
  formatSportLabel,
  formatTimeRemaining,
  formatTodayDate,
  formatWinCondition,
} from '../lib/format';
import { ProgressRing } from '../components/ProgressRing';
import { RaceTrack } from '../components/RaceTrack';
import { DashboardSkeleton, LedgerRowSkeleton } from '../components/Skeleton';

interface DashboardPageProps {
  me: MeResponse | null;
  competitions: CompetitionSummary[];
  guilds: GuildSummary[];
  activities: ActivityLogItem[];
  loading: boolean;
  error: string | null;
  onRetry: () => Promise<void>;
  api: {
    getCompetitionDetail: (id: string) => Promise<CompetitionDetail>;
    getGuildFeed: (guildId: string) => Promise<{ events: GuildEvent[] }>;
  };
  onQuickLog: (competitionId?: string | null) => void;
}

export const DashboardPage: React.FC<DashboardPageProps> = ({
  me,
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
  const [guildFeed, setGuildFeed] = useState<GuildEvent[]>([]);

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
    const primaryGuild = guilds[0];
    if (!primaryGuild) {
      setGuildFeed([]);
      return;
    }
    let active = true;
    api
      .getGuildFeed(primaryGuild.id)
      .then((res) => {
        if (active) setGuildFeed(res.events.slice(0, 5));
      })
      .catch(() => {
        if (active) setGuildFeed([]);
      });
    return () => {
      active = false;
    };
  }, [guilds[0]?.id, api]);

  const lastHealthSync = useMemo(() => {
    const hc = activities.find((a) => a.source === 'HEALTH_CONNECT');
    return hc ? formatRelativeTime(hc.recordedAt) : null;
  }, [activities]);

  if (loading && !me) {
    return <DashboardSkeleton />;
  }

  return (
    <div className="space-y-6">
      {/* Compact Header */}
      <header className="flex flex-col sm:flex-row sm:items-end sm:justify-between gap-4">
        <div className="space-y-1">
          <div className="text-xs font-medium uppercase tracking-[0.08em] text-ink-muted">
            {formatTodayDate()}
          </div>
          <div className="flex flex-wrap items-baseline gap-x-4 gap-y-1">
            <h1 className="text-2xl font-semibold tracking-tight text-ink">Today</h1>
            {me && (
              <p className="text-xs tabular-mono text-ink-secondary">
                Level {me.levelProgress.level} ·{' '}
                <span className="text-amber">{me.user.totalXp.toLocaleString()} XP</span> ·{' '}
                {me.user.currentStreak}d streak
              </p>
            )}
          </div>
        </div>

        <div className="flex items-center gap-2">
          <button type="button" className="gg-btn-secondary" onClick={() => onQuickLog(null)}>
            <Plus size={15} />
            <span>Log workout</span>
          </button>
          <button
            type="button"
            className="gg-btn-primary"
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
        {/* Left 65%: Single Primary Competition Anchor + Scannable Ledger */}
        <div className="space-y-6 min-w-0">
          {featured ? (
            <section className="gg-panel overflow-hidden" aria-label="Featured active competition">
              {/* Optional compact switcher when multiple active competitions exist */}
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

              <div className="p-6 space-y-6">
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
                    <h2 className="text-xl font-semibold tracking-tight text-ink">
                      {featured.name}
                    </h2>
                  </div>

                  <div className="flex flex-col items-end gap-1 shrink-0">
                    <span className="gg-xp-chip">{featured.calculatedXpPool} XP pool</span>
                    <span className="text-xs tabular-mono text-ink-muted">
                      {formatTimeRemaining(featured.endTime)}
                    </span>
                  </div>
                </div>

                {/* Single Hero Visual Anchor: Progress Ring + Primary Readout */}
                {(() => {
                  const denom = featured.targetValue ?? Math.max(1, featured.leaderValue);
                  const progress = Math.min(1, featured.myCurrentValue / denom);
                  const isFirst = featured.myRank === 1;
                  return (
                    <div className="flex flex-col sm:flex-row sm:items-center gap-6">
                      <ProgressRing
                        progress={progress}
                        valueText={`${Math.round(progress * 100)}%`}
                        labelText={featured.myRank ? `Rank #${featured.myRank}` : 'Open'}
                        size={128}
                        strokeWidth={10}
                        color={isFirst ? 'var(--accent-amber-arc)' : 'var(--accent-teal-arc)'}
                      />
                      <div className="flex-1 min-w-0 space-y-3">
                        <div className="space-y-1">
                          <div className="flex items-baseline flex-wrap gap-x-2">
                            <span className="text-3xl font-semibold tabular-mono tracking-tight text-ink">
                              {formatMetricValue(featured.myCurrentValue, featured.metricType)}
                            </span>
                            {featured.targetValue && (
                              <span className="text-sm tabular-mono text-ink-muted">
                                / {formatMetricValue(featured.targetValue, featured.metricType)}
                              </span>
                            )}
                          </div>
                          <p className="text-xs text-ink-secondary tabular-mono">
                            {featured.participantCount} participants · Leader at{' '}
                            {formatMetricValue(featured.leaderValue, featured.metricType)}
                          </p>
                        </div>

                        <div className="flex flex-wrap items-center gap-2">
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
                            Standings
                            <ChevronRight size={14} />
                          </button>
                        </div>
                      </div>
                    </div>
                  );
                })()}

                {/* Live Head-to-Head Race Track */}
                <div className="pt-2 border-t border-hairline">
                  {detailLoading && !featuredDetail ? (
                    <LedgerRowSkeleton count={3} />
                  ) : featuredDetail ? (
                    <RaceTrack
                      participants={featuredDetail.participants}
                      metricType={featuredDetail.metricType}
                      targetValue={featuredDetail.targetValue}
                      currentUserId={me?.user.id}
                      maxRows={5}
                    />
                  ) : (
                    <p className="text-xs text-ink-muted py-2">
                      Open standings to inspect full participant pace.
                    </p>
                  )}
                </div>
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

          {/* Secondary Active Competitions Ledger */}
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
                {secondaryComps.map((comp) => (
                  <button
                    key={comp.id}
                    type="button"
                    onClick={() => navigate(`/competitions/${comp.id}`)}
                    className="w-full px-5 py-3.5 flex items-center justify-between gap-4 text-left hover:bg-hover transition-colors duration-150 ease-out"
                  >
                    <div className="min-w-0 space-y-0.5">
                      <div className="text-sm font-medium text-ink truncate">{comp.name}</div>
                      <div className="text-xs text-ink-muted">
                        {formatSportLabel(comp.sportCategory)} · {formatTimeRemaining(comp.endTime)}
                      </div>
                    </div>
                    <div className="flex items-center gap-3 shrink-0 tabular-mono text-xs">
                      <span className={comp.myRank === 1 ? 'text-amber font-semibold' : 'text-ink-secondary'}>
                        {comp.myRank ? `#${comp.myRank}` : 'Open'}
                      </span>
                      <span className="text-ink font-medium hidden sm:inline">
                        {formatMetricValue(comp.myCurrentValue, comp.metricType)}
                      </span>
                      <ChevronRight size={14} className="text-ink-muted" />
                    </div>
                  </button>
                ))}
              </div>
            </section>
          )}
        </div>

        {/* Right 35%: Sync Status, Recent Activity Ledger & Guild Feed */}
        <aside className="space-y-6 min-w-0">
          {/* Level Progress & Sync Status */}
          <section className="gg-panel p-5 space-y-4">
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
              <span className="text-ink-secondary">Health Connect</span>
              <span className="tabular-mono text-ink font-medium">
                {lastHealthSync ? `Synced ${lastHealthSync}` : 'Manual logs only'}
              </span>
            </div>
          </section>

          {/* Recent Activity Ledger */}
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

          {/* Guild Feed */}
          <section className="gg-panel overflow-hidden">
            <div className="px-5 py-3 border-b border-hairline flex items-center justify-between">
              <h3 className="text-xs font-medium uppercase tracking-[0.06em] text-ink-muted">
                {guilds[0] ? guilds[0].name : 'Guild feed'}
              </h3>
              <button
                type="button"
                className="text-xs text-teal hover:underline font-medium"
                onClick={() => navigate(guilds[0] ? `/guilds/${guilds[0].id}` : '/guilds')}
              >
                {guilds[0] ? 'Open' : 'Guilds'}
              </button>
            </div>
            {guildFeed.length === 0 ? (
              <div className="px-5 py-6 space-y-2">
                <p className="text-sm text-ink-secondary">
                  {guilds[0] ? 'No guild events recorded yet.' : 'Join or create a guild to see team updates.'}
                </p>
                {!guilds[0] && (
                  <button
                    type="button"
                    className="gg-btn-subtle gg-btn-sm"
                    onClick={() => navigate('/guilds')}
                  >
                    Open guilds
                  </button>
                )}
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
        </aside>
      </div>
    </div>
  );
};
