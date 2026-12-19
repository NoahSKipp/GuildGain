import React, { useMemo } from 'react';
import { useNavigate } from 'react-router-dom';
import { Activity, Flame, Plus, Star, Trophy, Users } from 'lucide-react';
import type { ActivityLogItem, CompetitionSummary, MeResponse } from '../lib/api';
import { formatMetricValue, formatRelativeTime, formatSportLabel, sportAccent, sportPillClass } from '../lib/format';
import { ProgressRing } from '../components/ProgressRing';
import { SparklineChart } from '../components/SparklineChart';

interface DashboardPageProps {
  me: MeResponse | null;
  competitions: CompetitionSummary[];
  activities: ActivityLogItem[];
  onQuickLog: () => void;
}

export const DashboardPage: React.FC<DashboardPageProps> = ({
  me,
  competitions,
  activities,
  onQuickLog,
}) => {
  const navigate = useNavigate();

  const activeComps = useMemo(
    () => competitions.filter((c) => c.status === 'ACTIVE'),
    [competitions],
  );

  const sparklinePoints = useMemo(() => {
    const buckets = [0, 0, 0, 0, 0, 0, 0];
    const now = new Date();
    const todayUtc = Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate());
    for (const a of activities) {
      const d = new Date(a.recordedAt);
      const dayUtc = Date.UTC(d.getUTCFullYear(), d.getUTCMonth(), d.getUTCDate());
      const daysAgo = Math.floor((todayUtc - dayUtc) / 86_400_000);
      if (daysAgo >= 0 && daysAgo <= 6) {
        const score =
          a.metricType === 'STEPS'
            ? a.value / 1000
            : a.metricType === 'DISTANCE_KM'
              ? a.value * 2
              : a.metricType === 'VOLUME_KG'
                ? a.value / 500
                : a.metricType === 'ACTIVE_MINUTES'
                  ? a.value / 10
                  : a.metricType === 'CALORIES_KCAL'
                    ? a.value / 100
                    : a.value;
        buckets[6 - daysAgo]! += score;
      }
    }
    return buckets;
  }, [activities]);

  return (
    <div className="stack" style={{ gap: 20 }}>
      <div className="page-header" style={{ marginBottom: 0 }}>
        <div>
          <h1 className="page-title">Hey, {me?.user.displayName ?? 'Athlete'}</h1>
          <p className="page-subtitle">
            Level {me?.levelProgress.level ?? 1} • {(me?.user.totalXp ?? 0).toLocaleString()} Total XP
          </p>
        </div>
        <div className="row">
          <button className="btn btn-tonal" onClick={onQuickLog}>
            <Plus size={16} />
            Log Lift / Metric
          </button>
          <button className="btn btn-primary" onClick={() => navigate('/competitions?new=1')}>
            <Trophy size={16} />
            New Challenge
          </button>
        </div>
      </div>

      {/* KPI Row */}
      <div className="grid-4">
        <div className="card card-compact row" style={{ gap: 12 }}>
          <div className="brand-mark" style={{ background: 'var(--amber-soft)', color: 'var(--amber)' }}>
            <Star size={18} />
          </div>
          <div>
            <div className="small muted">Level</div>
            <div className="tnum" style={{ fontSize: 22, fontWeight: 800 }}>
              {me?.levelProgress.level ?? 1}
            </div>
          </div>
        </div>
        <div className="card card-compact row" style={{ gap: 12 }}>
          <div className="brand-mark" style={{ background: 'var(--coral-soft)', color: 'var(--coral)' }}>
            <Flame size={18} />
          </div>
          <div>
            <div className="small muted">Active Streak</div>
            <div className="tnum" style={{ fontSize: 22, fontWeight: 800 }}>
              {me?.user.currentStreak ?? 0}d
            </div>
          </div>
        </div>
        <div className="card card-compact row" style={{ gap: 12 }}>
          <div className="brand-mark" style={{ background: 'var(--primary-soft)', color: 'var(--primary)' }}>
            <Trophy size={18} />
          </div>
          <div>
            <div className="small muted">Wins</div>
            <div className="tnum" style={{ fontSize: 22, fontWeight: 800 }}>
              {me?.stats.competitionsWon ?? 0}
            </div>
          </div>
        </div>
        <div className="card card-compact row" style={{ gap: 12 }}>
          <div className="brand-mark" style={{ background: 'var(--teal-soft)', color: 'var(--teal)' }}>
            <Users size={18} />
          </div>
          <div>
            <div className="small muted">Guilds</div>
            <div className="tnum" style={{ fontSize: 22, fontWeight: 800 }}>
              {me?.stats.guildsCount ?? 0}
            </div>
          </div>
        </div>
      </div>

      {/* Sparkline + Level Progress */}
      <div className="grid-2">
        <div className="card stack">
          <div className="row-between">
            <div>
              <h3 style={{ margin: 0, fontSize: 16 }}>7-Day Activity Pulse</h3>
              <span className="small muted">Synced Health Connect & manual momentum</span>
            </div>
            <Activity size={18} style={{ color: 'var(--primary)' }} />
          </div>
          <SparklineChart points={sparklinePoints} height={92} />
        </div>

        <div className="card row" style={{ gap: 20 }}>
          <ProgressRing
            progress={me?.levelProgress.progress ?? 0}
            valueText={`L${me?.levelProgress.level ?? 1}`}
            labelText={`${Math.round((me?.levelProgress.progress ?? 0) * 100)}%`}
            size={96}
            color="var(--amber)"
          />
          <div className="stack" style={{ gap: 6, flex: 1 }}>
            <h3 style={{ margin: 0, fontSize: 16 }}>RPG Progression</h3>
            <span className="small muted tnum">
              {me?.levelProgress.xpIntoCurrentLevel ?? 0} / {me?.levelProgress.xpForNextLevel ?? 100} XP toward Level {(me?.levelProgress.level ?? 1) + 1}
            </span>
            <span className="pill pill-xp" style={{ width: 'fit-content' }}>
              {(me?.user.totalXp ?? 0).toLocaleString()} Total XP
            </span>
          </div>
        </div>
      </div>

      {/* Active Competitions */}
      <div className="stack">
        <div className="row-between">
          <h2 style={{ margin: 0, fontSize: 20 }}>Active Competitions ({activeComps.length})</h2>
          <button className="btn btn-ghost btn-sm" onClick={() => navigate('/competitions')}>
            View All
          </button>
        </div>

        {activeComps.length === 0 ? (
          <div className="card stack" style={{ alignItems: 'center', textAlign: 'center', padding: 32 }}>
            <h3 style={{ margin: 0 }}>No active competitions yet</h3>
            <p className="muted small" style={{ margin: 0 }}>
              Launch one of the 8 seeded sports presets or build a custom guild challenge.
            </p>
            <button className="btn btn-primary" onClick={() => navigate('/competitions')}>
              Browse Templates
            </button>
          </div>
        ) : (
          <div className="grid-2">
            {activeComps.map((comp) => {
              const denom = comp.targetValue ?? Math.max(1, comp.leaderValue);
              const progress = Math.min(1, comp.myCurrentValue / denom);
              const color = comp.myRank === 1 ? 'var(--amber)' : sportAccent(comp.sportCategory);
              return (
                <div
                  key={comp.id}
                  className="card card-clickable row"
                  style={{ gap: 16 }}
                  onClick={() => navigate(`/competitions/${comp.id}`)}
                >
                  <ProgressRing
                    progress={progress}
                    valueText={`${Math.round(progress * 100)}%`}
                    labelText={comp.myRank ? `#${comp.myRank}` : 'Open'}
                    size={76}
                    color={color}
                  />
                  <div className="stack" style={{ gap: 6, flex: 1, minWidth: 0 }}>
                    <div style={{ fontWeight: 700, fontSize: 16 }}>{comp.name}</div>
                    <div className="row wrap" style={{ gap: 6 }}>
                      <span className={`pill ${sportPillClass(comp.sportCategory)}`}>
                        {formatSportLabel(comp.sportCategory)}
                      </span>
                      <span className="pill pill-xp">{comp.calculatedXpPool} XP</span>
                    </div>
                    <div className="small muted tnum">
                      {formatMetricValue(comp.myCurrentValue, comp.metricType)}
                      {comp.targetValue ? ` / ${formatMetricValue(comp.targetValue, comp.metricType)}` : ''}
                    </div>
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>

      {/* Recent Activity */}
      <div className="stack">
        <h2 style={{ margin: 0, fontSize: 20 }}>Recent Activity</h2>
        {activities.length === 0 ? (
          <div className="card small muted">
            No logged activity yet. Sync from the Android app or click <strong>Log Activity</strong> to record a workout.
          </div>
        ) : (
          <div className="card stack" style={{ gap: 10 }}>
            {activities.slice(0, 8).map((a) => (
              <div
                key={a.id}
                className="row-between"
                style={{ paddingBottom: 8, borderBottom: '1px solid var(--border)' }}
              >
                <div className="stack" style={{ gap: 2 }}>
                  <span style={{ fontWeight: 600, fontSize: 14 }}>
                    {formatMetricValue(a.value, a.metricType)}
                  </span>
                  <span className="small muted">
                    {a.source === 'HEALTH_CONNECT' ? 'Health Connect' : 'Manual'} •{' '}
                    {formatRelativeTime(a.recordedAt)}
                  </span>
                </div>
                <span className={`pill ${a.source === 'HEALTH_CONNECT' ? 'pill-primary' : 'pill-purple'}`}>
                  {a.metricType.replace('_', ' ')}
                </span>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
};
