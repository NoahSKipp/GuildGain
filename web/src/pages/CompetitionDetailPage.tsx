import React, { useCallback, useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { ArrowLeft, Plus, Trash2 } from 'lucide-react';
import type { CompetitionDetail } from '../lib/api';
import {
  formatMetricValue,
  formatSportLabel,
  formatTimeRemaining,
  formatWinCondition,
} from '../lib/format';
import {
  AvatarProgressRing,
  CompetitionActivityFeed,
  CompetitionTrajectoryChart,
  HeadToHeadMatchupCard,
  MirroredBreakdownCard,
  ProportionalRaceTrack,
} from '../components/CompetitionVisuals';
import { HorizontalComparisonBar } from '../components/HorizontalComparisonBar';
import { LogActivityModal, type LogModalTab } from '../components/LogActivityModal';
import { CompetitionDetailSkeleton } from '../components/Skeleton';

interface CompetitionDetailPageProps {
  api: {
    getCompetitionDetail: (id: string) => Promise<CompetitionDetail>;
    joinCompetition: (id: string) => Promise<unknown>;
    leaveCompetition: (id: string) => Promise<unknown>;
    deleteCompetition: (id: string) => Promise<unknown>;
    logManualActivity: (body: {
      competitionId?: string | null;
      metricType: string;
      value?: number;
      exerciseName?: string;
      sets?: number;
      reps?: number;
      weightKg?: number;
    }) => Promise<unknown>;
  };
  onGlobalRefresh: () => Promise<void>;
  currentUserId?: string;
}

export const CompetitionDetailPage: React.FC<CompetitionDetailPageProps> = ({
  api,
  onGlobalRefresh,
  currentUserId,
}) => {
  const { id } = useParams<{ id: string }>();
  const navigate = useNavigate();
  const [detail, setDetail] = useState<CompetitionDetail | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [actionBusy, setActionBusy] = useState(false);
  const [confirmDelete, setConfirmDelete] = useState(false);
  const [showLog, setShowLog] = useState(false);

  const load = useCallback(async () => {
    if (!id) return;
    try {
      setError(null);
      setDetail(await api.getCompetitionDetail(id));
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to load competition.');
    }
  }, [id, api]);

  useEffect(() => {
    void load();
  }, [load]);

  if (error) {
    return (
      <div className="space-y-4">
        <button type="button" className="gg-btn-ghost gg-btn-sm" onClick={() => navigate('/competitions')}>
          <ArrowLeft size={14} /> Competitions
        </button>
        <div className="gg-error-banner" role="alert">{error}</div>
      </div>
    );
  }

  if (!detail) return <CompetitionDetailSkeleton />;

  const analytics = detail.analytics ?? null;
  const h2h = analytics?.mode === 'HEAD_TO_HEAD' ? analytics.headToHead : null;
  const statsByUserId = new Map(
    (analytics?.participants ?? []).map((s) => [s.userId, s]),
  );
  const leftParticipant = h2h
    ? detail.participants.find((p) => p.userId === h2h.leftUserId) ?? detail.participants[0]
    : undefined;
  const rightParticipant = h2h
    ? detail.participants.find((p) => p.userId === h2h.rightUserId) ?? detail.participants[1]
    : undefined;

  const isPeriodRule = Boolean(detail.currentPeriod && detail.currentPeriod.totalPeriods > 0);
  const leaderMax = Math.max(
    detail.targetValue ?? 0,
    ...detail.participants.map((p) => p.currentValue),
    1,
  );
  const defaultLogTab: LogModalTab =
    detail.metricType === 'REPS'
      ? 'reps'
      : detail.metricType === 'DURATION_SECONDS'
        ? 'duration'
        : detail.metricType === 'VOLUME_KG'
          ? 'strength'
          : 'general';

  return (
    <div className="space-y-5">
      <button type="button" className="gg-btn-ghost gg-btn-sm -ml-2" onClick={() => navigate('/competitions')}>
        <ArrowLeft size={14} />
        <span>Competitions</span>
      </button>

      <div className="grid grid-cols-1 lg:grid-cols-[minmax(0,65fr)_minmax(0,35fr)] gap-6 items-start">
        {/* Left 65%: Matchup / Race Track + Breakdown + Trajectory + Standings + Feed */}
        <div className="space-y-5 min-w-0">
          <div className="space-y-1.5">
            <div className="flex flex-wrap items-center gap-2">
              <span className="gg-chip">{formatSportLabel(detail.sportCategory)}</span>
              <span className="text-xs text-ink-muted">{formatWinCondition(detail.winCondition)}</span>
              {detail.guildName && (
                <span className="text-xs text-ink-muted">· {detail.guildName}</span>
              )}
            </div>
            <h1 className="text-2xl font-semibold tracking-tight text-ink">{detail.name}</h1>
            {detail.description && (
              <p className="text-sm text-ink-secondary">{detail.description}</p>
            )}
          </div>

          {analytics && h2h && leftParticipant && rightParticipant ? (
            <>
              <HeadToHeadMatchupCard
                competition={detail}
                analytics={analytics}
                h2h={h2h}
                currentUserId={currentUserId}
              />
              <MirroredBreakdownCard
                leftParticipant={leftParticipant}
                rightParticipant={rightParticipant}
                rows={h2h.breakdownRows}
              />
            </>
          ) : (
            <section className="gg-panel p-6 space-y-5">
              {detail.currentPeriod && (
                <div className="p-3.5 rounded-md bg-subtle border border-hairline flex flex-col sm:flex-row sm:items-center sm:justify-between gap-2">
                  <div className="space-y-0.5">
                    <div className="text-xs uppercase tracking-[0.06em] text-ink-muted">
                      {detail.currentPeriod.label} of {detail.currentPeriod.totalPeriods}
                    </div>
                    <div className="text-sm font-medium text-ink tabular-mono">
                      Quota: {formatMetricValue(detail.currentPeriod.effectiveTarget, detail.metricType, detail.unitLabel)}
                    </div>
                  </div>
                  <div className="text-xs tabular-mono text-ink-secondary">
                    Logged today:{' '}
                    <span className={detail.currentPeriod.myValue >= detail.currentPeriod.effectiveTarget ? 'text-teal font-semibold' : 'text-ink font-medium'}>
                      {formatMetricValue(detail.currentPeriod.myValue, detail.metricType, detail.unitLabel)}
                    </span>
                  </div>
                </div>
              )}

              <ProportionalRaceTrack
                participants={detail.participants}
                metricType={detail.metricType}
                targetValue={detail.targetValue}
                unitLabel={detail.unitLabel}
                currentUserId={currentUserId}
                elapsedPct={analytics?.timeProgress.elapsedPct}
                dayLabel={analytics?.timeProgress.dayLabel}
                maxMarkers={6}
              />
            </section>
          )}

          {analytics && analytics.dailySeries.length > 0 && (
            <CompetitionTrajectoryChart
              series={analytics.dailySeries}
              participants={detail.participants}
              metricType={detail.metricType}
              unitLabel={detail.unitLabel}
              currentUserId={currentUserId}
            />
          )}

          <section className="gg-panel overflow-hidden">
            <div className="px-5 py-3 border-b border-hairline flex items-center justify-between text-xs text-ink-muted">
              <span className="uppercase tracking-[0.06em] font-medium">
                Standings ({detail.participants.length})
              </span>
              <span className="tabular-mono">
                {detail.targetValue
                  ? `Target ${formatMetricValue(detail.targetValue, detail.metricType, detail.unitLabel)}`
                  : 'Open-ended'}
              </span>
            </div>

            {detail.participants.length === 0 ? (
              <div className="p-6 text-sm text-ink-secondary">
                No participants joined yet.
              </div>
            ) : (
              <div className="divide-y divide-hairline">
                {detail.participants.map((p) => {
                  const isFirst = p.rank === 1 && !p.isEliminated;
                  const pStats = statsByUserId.get(p.userId);
                  const dqThreshold =
                    detail.rulesConfig?.maxMissedDays ??
                    (detail.rulesConfig?.eliminateOnMiss || detail.winCondition === 'LAST_STANDING'
                      ? (detail.rulesConfig?.gracePeriods ?? 0) + 1
                      : null);
                  const statusTag = p.isEliminated
                    ? dqThreshold != null
                      ? `Disqualified · ${p.missedPeriods ?? 0}/${dqThreshold} missed`
                      : 'Disqualified'
                    : isPeriodRule
                      ? `${p.completedPeriods ?? 0} cleared${
                          dqThreshold != null
                            ? ` · ${p.missedPeriods ?? 0}/${dqThreshold} missed`
                            : (p.missedPeriods ?? 0) > 0
                              ? ` · ${p.missedPeriods} missed`
                              : ''
                        }`
                      : dqThreshold != null
                        ? `${p.missedPeriods ?? 0}/${dqThreshold} missed${
                            pStats && pStats.todayValue > 0
                              ? ` · Today +${formatMetricValue(pStats.todayValue, detail.metricType, detail.unitLabel)}`
                              : ''
                          }`
                        : pStats && pStats.todayValue > 0
                          ? `Today +${formatMetricValue(pStats.todayValue, detail.metricType, detail.unitLabel)}`
                          : `Lvl ${p.level} · @${p.username}`;
                  const goalPct = pStats ? pStats.goalPct / 100 : p.currentValue / leaderMax;
                  return (
                    <div key={p.userId} className="px-5 py-3.5 flex items-center gap-3.5">
                      <span
                        className={`w-5 text-sm tabular-mono font-semibold text-right shrink-0 ${
                          isFirst ? 'text-amber' : 'text-ink-muted'
                        }`}
                      >
                        {p.rank}
                      </span>
                      <AvatarProgressRing
                        name={p.displayName}
                        avatarUrl={p.avatarUrl}
                        progress={goalPct}
                        size={42}
                        strokeWidth={3}
                        color={
                          isFirst
                            ? 'var(--accent-amber-arc)'
                            : currentUserId && p.userId === currentUserId
                              ? 'var(--accent-teal-arc)'
                              : 'var(--accent-opponent)'
                        }
                      />
                      <div className="flex-1 min-w-0 space-y-1.5">
                        <div className="flex items-center justify-between gap-2">
                          <div className="flex items-center gap-2 min-w-0">
                            <span className="text-sm font-medium text-ink truncate">
                              {p.displayName}
                              {currentUserId && p.userId === currentUserId && (
                                <span className="ml-1.5 text-xs text-ink-muted font-normal">(You)</span>
                              )}
                            </span>
                            {p.isEliminated && (
                              <span className="px-1.5 py-0.5 rounded-sm text-[11px] bg-subtle border border-hairline text-error">
                                Disqualified
                              </span>
                            )}
                          </div>
                          {p.xpAwarded > 0 && (
                            <span className="gg-xp-chip shrink-0">+{p.xpAwarded} XP</span>
                          )}
                        </div>
                        <HorizontalComparisonBar
                          label={statusTag}
                          valueText={formatMetricValue(p.currentValue, detail.metricType, detail.unitLabel)}
                          fraction={p.currentValue / leaderMax}
                          color={isFirst ? 'var(--accent-amber-arc)' : 'var(--accent-teal-arc)'}
                        />
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </section>

          {analytics && analytics.recentFeed.length > 0 && (
            <CompetitionActivityFeed items={analytics.recentFeed} unitLabel={detail.unitLabel} />
          )}
        </div>

        {/* Right 35%: Rules, Schedule Summary, Payout Breakdown & Actions */}
        <aside className="gg-panel p-5 space-y-5">
          <div className="flex items-baseline justify-between">
            <span className="text-xs font-medium uppercase tracking-[0.06em] text-ink-muted">
              Challenge rules
            </span>
            <span className="gg-xp-chip">{detail.calculatedXpPool} XP</span>
          </div>

          <dl className="divide-y divide-hairline border-y border-hairline text-xs">
            <div className="py-2.5 flex items-center justify-between gap-3">
              <dt className="text-ink-secondary">Win condition</dt>
              <dd className="text-ink font-medium">{formatWinCondition(detail.winCondition)}</dd>
            </div>
            {detail.rulesConfig?.exerciseFilter && (
              <div className="py-2.5 flex items-center justify-between gap-3">
                <dt className="text-ink-secondary">Exercise</dt>
                <dd className="text-ink font-medium">{detail.rulesConfig.exerciseFilter}</dd>
              </div>
            )}
            {(() => {
              const rules = detail.rulesConfig;
              const dqThreshold =
                rules?.maxMissedDays ??
                (rules?.eliminateOnMiss || detail.winCondition === 'LAST_STANDING'
                  ? (rules?.gracePeriods ?? 0) + 1
                  : null);
              if (dqThreshold == null) return null;
              const modeLabel = rules?.missCountMode === 'CONSECUTIVE' ? 'in a row' : 'total';
              const valueText =
                dqThreshold === 1
                  ? '1st missed day'
                  : `${dqThreshold} missed days ${modeLabel}`;
              return (
                <div className="py-2.5 flex items-center justify-between gap-3">
                  <dt className="text-ink-secondary">Disqualification</dt>
                  <dd className="tabular-mono text-ink font-medium">{valueText}</dd>
                </div>
              );
            })()}
            {detail.rulesConfig?.dailyCap != null && (
              <div className="py-2.5 flex items-center justify-between gap-3">
                <dt className="text-ink-secondary">Daily cap</dt>
                <dd className="tabular-mono text-ink font-medium">
                  {formatMetricValue(detail.rulesConfig.dailyCap, detail.metricType, detail.unitLabel)}
                </dd>
              </div>
            )}
            {detail.rulesConfig?.weekendMultiplier && detail.rulesConfig.weekendMultiplier !== 1 && (
              <div className="py-2.5 flex items-center justify-between gap-3">
                <dt className="text-ink-secondary">Weekend bonus</dt>
                <dd className="tabular-mono text-ink font-medium">{detail.rulesConfig.weekendMultiplier}×</dd>
              </div>
            )}
            <div className="py-2.5 flex items-center justify-between gap-3">
              <dt className="text-ink-secondary">Time left</dt>
              <dd className="tabular-mono text-ink font-medium">
                {detail.status === 'ACTIVE' ? formatTimeRemaining(detail.endTime) : detail.status}
              </dd>
            </div>
            <div className="py-2.5 flex items-center justify-between gap-3">
              <dt className="text-ink-secondary">1st place payout</dt>
              <dd className="tabular-mono text-amber font-medium">
                {detail.payoutBreakdown.firstPlaceXp} XP{' '}
                <span className="text-ink-muted">
                  ({detail.payoutBreakdown.rule === 'TOP_HEAVY_75_25' ? '75%' : '100%'})
                </span>
              </dd>
            </div>
            {detail.payoutBreakdown.rule === 'TOP_HEAVY_75_25' && (
              <div className="py-2.5 flex items-center justify-between gap-3">
                <dt className="text-ink-secondary">2nd place payout</dt>
                <dd className="tabular-mono text-ink font-medium">
                  {detail.payoutBreakdown.secondPlaceXp} XP <span className="text-ink-muted">(25%)</span>
                </dd>
              </div>
            )}
          </dl>

          {detail.schedulePreview && detail.schedulePreview.totalPeriods > 0 && (
            <div className="space-y-2 text-xs">
              <div className="text-ink-muted">{detail.schedulePreview.summaryText}</div>
              <div className="divide-y divide-hairline border-y border-hairline">
                {detail.schedulePreview.checkpoints.map((cp) => (
                  <div key={cp.periodNumber} className="py-1.5 flex items-center justify-between">
                    <span className="text-ink-secondary">{cp.label}</span>
                    <span className="tabular-mono text-ink">
                      {formatMetricValue(cp.target, detail.metricType, detail.unitLabel)}
                    </span>
                  </div>
                ))}
              </div>
            </div>
          )}

          <div className="space-y-2">
            {detail.joined && detail.status === 'ACTIVE' && (
              <button
                type="button"
                className="gg-btn-primary w-full"
                onClick={() => setShowLog(true)}
              >
                <Plus size={15} />
                Log progress
              </button>
            )}
            {detail.status !== 'COMPLETED' && detail.status !== 'CANCELLED' && (
              detail.joined ? (
                <button
                  type="button"
                  className="gg-btn-secondary w-full"
                  disabled={actionBusy}
                  onClick={async () => {
                    setActionBusy(true);
                    try {
                      await api.leaveCompetition(detail.id);
                      await load();
                      await onGlobalRefresh();
                    } finally {
                      setActionBusy(false);
                    }
                  }}
                >
                  Leave competition
                </button>
              ) : (
                <button
                  type="button"
                  className="gg-btn-primary w-full"
                  disabled={actionBusy}
                  onClick={async () => {
                    setActionBusy(true);
                    try {
                      await api.joinCompetition(detail.id);
                      await load();
                      await onGlobalRefresh();
                    } finally {
                      setActionBusy(false);
                    }
                  }}
                >
                  Join competition
                </button>
              )
            )}
            {(detail.canDelete || (currentUserId && detail.creatorId === currentUserId)) && (
              <div className="pt-2 border-t border-hairline">
                {!confirmDelete ? (
                  <button
                    type="button"
                    className="gg-btn-danger w-full"
                    disabled={actionBusy}
                    onClick={() => setConfirmDelete(true)}
                  >
                    <Trash2 size={14} />
                    <span>Delete challenge</span>
                  </button>
                ) : (
                  <div className="space-y-2 p-3 rounded-md bg-subtle border border-hairline">
                    <p className="text-xs text-ink-secondary">
                      Permanently delete this challenge and all participant standings?
                    </p>
                    <div className="flex gap-2">
                      <button
                        type="button"
                        className="gg-btn-danger gg-btn-sm flex-1"
                        disabled={actionBusy}
                        onClick={async () => {
                          setActionBusy(true);
                          try {
                            await api.deleteCompetition(detail.id);
                            await onGlobalRefresh();
                            navigate('/competitions');
                          } catch (err) {
                            setError(err instanceof Error ? err.message : 'Unable to delete challenge.');
                            setConfirmDelete(false);
                          } finally {
                            setActionBusy(false);
                          }
                        }}
                      >
                        Confirm delete
                      </button>
                      <button
                        type="button"
                        className="gg-btn-secondary gg-btn-sm flex-1"
                        disabled={actionBusy}
                        onClick={() => setConfirmDelete(false)}
                      >
                        Cancel
                      </button>
                    </div>
                  </div>
                )}
              </div>
            )}
          </div>
        </aside>
      </div>

      {showLog && (
        <LogActivityModal
          competitionId={detail.id}
          defaultTab={defaultLogTab}
          defaultMetricType={detail.metricType}
          defaultExerciseName={detail.rulesConfig?.exerciseFilter}
          defaultValue={
            detail.currentPeriod
              ? Math.max(1, detail.currentPeriod.effectiveTarget - detail.currentPeriod.myValue)
              : undefined
          }
          onClose={() => setShowLog(false)}
          onSubmit={async (payload) => {
            await api.logManualActivity(payload);
            await load();
            await onGlobalRefresh();
          }}
        />
      )}
    </div>
  );
};
