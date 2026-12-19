import React, { useCallback, useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { ArrowLeft, Dumbbell } from 'lucide-react';
import type { CompetitionDetail } from '../lib/api';
import {
  formatMetricValue,
  formatSportLabel,
  formatWinCondition,
  sportPillClass,
} from '../lib/format';
import { Avatar } from '../components/Avatar';
import { HorizontalComparisonBar } from '../components/HorizontalComparisonBar';
import { LogActivityModal } from '../components/LogActivityModal';

interface CompetitionDetailPageProps {
  api: {
    getCompetitionDetail: (id: string) => Promise<CompetitionDetail>;
    joinCompetition: (id: string) => Promise<unknown>;
    leaveCompetition: (id: string) => Promise<unknown>;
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
}

export const CompetitionDetailPage: React.FC<CompetitionDetailPageProps> = ({
  api,
  onGlobalRefresh,
}) => {
  const { id } = useParams<{ id: string }>();
  const navigate = useNavigate();
  const [detail, setDetail] = useState<CompetitionDetail | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [showLog, setShowLog] = useState(false);

  const load = useCallback(async () => {
    if (!id) return;
    try {
      setError(null);
      setDetail(await api.getCompetitionDetail(id));
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to load competition');
    }
  }, [id, api]);

  useEffect(() => {
    void load();
  }, [load]);

  if (error) {
    return (
      <div className="stack">
        <button className="btn btn-ghost btn-sm" style={{ width: 'fit-content' }} onClick={() => navigate('/competitions')}>
          <ArrowLeft size={14} /> Back
        </button>
        <div className="error-banner">{error}</div>
      </div>
    );
  }

  if (!detail) return <div className="muted">Loading competition…</div>;

  const leaderMax = Math.max(
    detail.targetValue ?? 1,
    ...detail.participants.map((p) => p.currentValue),
    1,
  );

  return (
    <div className="stack" style={{ gap: 18 }}>
      <button className="btn btn-ghost btn-sm" style={{ width: 'fit-content' }} onClick={() => navigate('/competitions')}>
        <ArrowLeft size={14} /> Back to Competitions
      </button>

      <div className="card stack" style={{ gap: 12 }}>
        <div className="row-between">
          <div>
            <h1 className="page-title" style={{ fontSize: 24 }}>{detail.name}</h1>
            {detail.description && <p className="page-subtitle">{detail.description}</p>}
          </div>
          <span className="pill pill-xp">{detail.calculatedXpPool} XP Pool</span>
        </div>

        <div className="row wrap" style={{ gap: 8 }}>
          <span className={`pill ${sportPillClass(detail.sportCategory)}`}>
            {formatSportLabel(detail.sportCategory)}
          </span>
          <span className="pill" style={{ background: 'var(--surface-elevated)' }}>
            {formatWinCondition(detail.winCondition)}
          </span>
          <span className="pill" style={{ background: 'var(--surface-elevated)' }}>
            {detail.status}
          </span>
        </div>

        <div className="small" style={{ color: 'var(--amber)', fontWeight: 600 }}>
          {detail.payoutBreakdown.rule === 'TOP_HEAVY_75_25'
            ? `Payout: 1st ${detail.payoutBreakdown.firstPlaceXp} XP (75%) • 2nd ${detail.payoutBreakdown.secondPlaceXp} XP (25%) • 3rd+ 0 XP`
            : `Payout: Winner-takes-all ${detail.payoutBreakdown.firstPlaceXp} XP (100%)`}
        </div>

        <div className="row wrap">
          {detail.status !== 'COMPLETED' && detail.status !== 'CANCELLED' && (
            detail.joined ? (
              <button
                className="btn btn-ghost"
                onClick={async () => {
                  await api.leaveCompetition(detail.id);
                  await load();
                  await onGlobalRefresh();
                }}
              >
                Leave
              </button>
            ) : (
              <button
                className="btn btn-primary"
                onClick={async () => {
                  await api.joinCompetition(detail.id);
                  await load();
                  await onGlobalRefresh();
                }}
              >
                Join Competition
              </button>
            )
          )}
          {detail.joined && detail.status === 'ACTIVE' && (
            <button className="btn btn-tonal" onClick={() => setShowLog(true)}>
              <Dumbbell size={16} />
              Log Progress
            </button>
          )}
        </div>
      </div>

      <h2 style={{ margin: 0, fontSize: 20 }}>Leaderboard ({detail.participants.length})</h2>
      <div className="stack">
        {detail.participants.map((p) => (
          <div key={p.userId} className="card card-compact row" style={{ gap: 14 }}>
            <span
              className="tnum"
              style={{
                fontWeight: 800,
                fontSize: 18,
                width: 34,
                color: p.rank === 1 ? 'var(--amber)' : 'var(--text-secondary)',
              }}
            >
              #{p.rank}
            </span>
            <Avatar name={p.displayName} avatarUrl={p.avatarUrl} size={42} />
            <div className="stack" style={{ flex: 1, gap: 6 }}>
              <div className="row-between">
                <span style={{ fontWeight: 700 }}>{p.displayName}</span>
                {p.xpAwarded > 0 && <span className="pill pill-xp">+{p.xpAwarded} XP</span>}
              </div>
              <HorizontalComparisonBar
                label={`Lvl ${p.level} • @${p.username}`}
                valueText={formatMetricValue(p.currentValue, detail.metricType)}
                fraction={p.currentValue / leaderMax}
                color={p.rank === 1 ? 'var(--amber)' : 'var(--primary)'}
              />
            </div>
          </div>
        ))}
      </div>

      {showLog && (
        <LogActivityModal
          competitionId={detail.id}
          defaultTab={detail.metricType === 'VOLUME_KG' ? 'strength' : 'general'}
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
