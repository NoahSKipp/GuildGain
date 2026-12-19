import React, { useMemo } from 'react';
import { useNavigate } from 'react-router-dom';
import { ChevronRight, Plus } from 'lucide-react';
import type { ActivityLogItem, CompetitionSummary, MeResponse } from '../lib/api';
import {
  formatMetricValue,
  formatRelativeTime,
  formatSportLabel,
  formatTodayDate,
  sportAccent,
  sportPillClass,
} from '../lib/format';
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

  const barPoints = useMemo(() => {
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

  const firstName = me?.user.displayName?.split(' ')[0] ?? 'Athlete';

  return (
    <div className="stack" style={{ gap: 24 }}>
      {/* Today Header */}
      <div className="page-header">
        <div>
          <div className="eyebrow">Today · {formatTodayDate()}</div>
          <h1 className="page-title">Good to see you, {firstName}</h1>
        </div>
        <div className="row">
          <button className="btn btn-tonal" onClick={onQuickLog}>
            <Plus size={16} />
            Log workout
          </button>
          <button className="btn btn-primary" onClick={() => navigate('/competitions?new=1')}>
            New challenge
          </button>
        </div>
      </div>

      {/* Hero Focus Card (No nested bordered cards) */}
      <section className="card hero-card">
        <div className="row" style={{ gap: 24 }}>
          <ProgressRing
            progress={me?.levelProgress.progress ?? 0}
            valueText={`L${me?.levelProgress.level ?? 1}`}
            labelText={`${Math.round((me?.levelProgress.progress ?? 0) * 100)}%`}
            size={140}
            strokeWidth={13}
            color="var(--primary)"
          />
          <div className="stack" style={{ gap: 6 }}>
            <span className="eyebrow">Total Experience</span>
            <div className="hero-metric">{(me?.user.totalXp ?? 0).toLocaleString()}</div>
            <span className="small muted tnum">
              {me?.levelProgress.xpIntoCurrentLevel ?? 0} of {me?.levelProgress.xpForNextLevel ?? 100} XP to Level {(me?.levelProgress.level ?? 1) + 1}
            </span>
          </div>
        </div>

        <div className="hero-stats">
          <div className="tonal-tile">
            <span className="eyebrow">Streak</span>
            <span className="stat-value" style={{ color: 'var(--coral)' }}>
              {me?.user.currentStreak ?? 0}d
            </span>
            <span className="small muted">Best {me?.user.longestStreak ?? 0}d</span>
          </div>
          <div className="tonal-tile">
            <span className="eyebrow">Wins</span>
            <span className="stat-value" style={{ color: 'var(--amber)' }}>
              {me?.stats.competitionsWon ?? 0}
            </span>
            <span className="small muted">{activeComps.length} active</span>
          </div>
          <div className="tonal-tile">
            <span className="eyebrow">Guilds</span>
            <span className="stat-value">{me?.stats.guildsCount ?? 0}</span>
            <span className="small muted">Squads</span>
          </div>
        </div>
      </section>

      {/* Activity Pulse & Recent Log */}
      <section className="grid-2">
        <div className="card stack" style={{ gap: 18 }}>
          <div className="row-between">
            <div>
              <span className="eyebrow">Activity</span>
              <h2 className="section-heading" style={{ marginTop: 4 }}>Last 7 days</h2>
            </div>
            <span className="pill pill-primary">Momentum</span>
          </div>
          <SparklineChart points={barPoints} height={132} />
        </div>

        <div className="stack" style={{ gap: 10 }}>
          <div className="row-between" style={{ padding: '0 4px' }}>
            <h2 className="section-heading">Recent activity</h2>
            <button className="btn btn-ghost btn-sm" onClick={onQuickLog}>
              + Log
            </button>
          </div>
          {activities.length === 0 ? (
            <div className="card small muted" style={{ flex: 1, display: 'grid', placeItems: 'center', textAlign: 'center' }}>
              Sync from the Android companion app or log a workout to see activity here.
            </div>
          ) : (
            <div className="list-group" style={{ flex: 1 }}>
              {activities.slice(0, 5).map((a) => (
                <div key={a.id} className="list-row">
                  <div className="row" style={{ gap: 12 }}>
                    <span
                      className="source-dot"
                      style={{
                        background: a.source === 'HEALTH_CONNECT' ? 'var(--primary)' : 'var(--sage)',
                      }}
                    />
                    <div className="stack" style={{ gap: 2 }}>
                      <span className="tnum" style={{ fontWeight: 600, fontSize: 14 }}>
                        {formatMetricValue(a.value, a.metricType)}
                      </span>
                      <span className="small muted">
                        {a.source === 'HEALTH_CONNECT' ? 'Health Connect' : 'Manual log'}
                      </span>
                    </div>
                  </div>
                  <span className="small muted">{formatRelativeTime(a.recordedAt)}</span>
                </div>
              ))}
            </div>
          )}
        </div>
      </section>

      {/* Active Competitions */}
      <section className="stack" style={{ gap: 14 }}>
        <div className="row-between" style={{ padding: '0 4px' }}>
          <h2 className="section-heading">Active competitions ({activeComps.length})</h2>
          <button className="btn btn-ghost btn-sm" onClick={() => navigate('/competitions')}>
            See all <ChevronRight size={14} />
          </button>
        </div>

        {activeComps.length === 0 ? (
          <div className="card row-between" style={{ padding: '26px 28px' }}>
            <div className="stack" style={{ gap: 4 }}>
              <h3 style={{ margin: 0, fontSize: 17 }}>Start your first challenge</h3>
              <p className="small muted" style={{ margin: 0 }}>
                Launch one of 8 sports presets for running, steps, strength, or cardio.
              </p>
            </div>
            <button className="btn btn-primary" onClick={() => navigate('/competitions')}>
              Browse presets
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
                  style={{ gap: 18 }}
                  onClick={() => navigate(`/competitions/${comp.id}`)}
                >
                  <ProgressRing
                    progress={progress}
                    valueText={`${Math.round(progress * 100)}%`}
                    labelText={comp.myRank ? `#${comp.myRank}` : 'Open'}
                    size={78}
                    strokeWidth={8}
                    color={color}
                  />
                  <div className="stack" style={{ gap: 8, flex: 1, minWidth: 0 }}>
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
      </section>
    </div>
  );
};
