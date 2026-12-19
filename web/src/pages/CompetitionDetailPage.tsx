import React, { useCallback, useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { ArrowLeft, Plus } from 'lucide-react';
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
    <div className="stack" style={{ gap: 22 }}>
      <button className="btn btn-ghost btn-sm" style={{ width: 'fit-content' }} onClick={() => navigate('/competitions')}>
        <ArrowLeft size={14} /> Competitions
      </button>

      <div className="card stack" style={{ gap: 14 }}>
        <div className="row-between">
          <div>
            <span className="eyebrow">{detail.status}</span>
            <h1 className="page-title" style={{ fontSize: 28 }}>{detail.name}</h1>
            {detail.description && <p className="page-subtitle">{detail.description}</p>}
          </div>
          <span className="pill pill-xp">{detail.calculatedXpPool} XP pool</span>
        </div>

        <div className="row wrap" style={{ gap: 8 }}>
          <span className={`pill ${sportPillClass(detail.sportCategory)}`}>
            {formatSportLabel(detail.sportCategory)}
          </span>
          <span className="pill pill-neutral">
            {formatWinCondition(detail.winCondition)}
          </span>
          {detail.guildName && <span className="pill pill-neutral">{detail.guildName}</span>}
        </div>

        <div className="small muted">
          {detail.payoutBreakdown.rule === 'TOP_HEAVY_75_25'
            ? `Payout split: 1st earns ${detail.payoutBreakdown.firstPlaceXp} XP (75%) · 2nd earns ${detail.payoutBreakdown.secondPlaceXp} XP (25%)`
            : `Winner takes all: ${detail.payoutBreakdown.firstPlaceXp} XP (100%)`}
        </div>

        <div className="row wrap">
          {detail.status !== 'COMPLETED' && detail.status !== 'CANCELLED' && (
            detail.joined ? (
              <button
                className="btn btn-outline"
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
                Join competition
              </button>
            )
          )}
          {detail.joined && detail.status === 'ACTIVE' && (
            <button className="btn btn-tonal" onClick={() => setShowLog(true)}>
              <Plus size={16} />
              Log progress
            </button>
          )}
        </div>
      </div>

      <div className="stack" style={{ gap: 12 }}>
        <h2 className="section-heading">Standings ({detail.participants.length})</h2>
        <div className="list-group">
          {detail.participants.map((p) => (
            <div key={p.userId} className="list-row" style={{ gap: 16 }}>
              <span className={`rank-num ${p.rank <= 3 ? `rank-${p.rank}` : ''}`}>
                {p.rank}
              </span>
              <Avatar name={p.displayName} avatarUrl={p.avatarUrl} size={42} />
              <div className="stack" style={{ flex: 1, gap: 6 }}>
                <div className="row-between">
                  <span style={{ fontWeight: 600 }}>{p.displayName}</span>
                  {p.xpAwarded > 0 && <span className="pill pill-xp">+{p.xpAwarded} XP</span>}
                </div>
                <HorizontalComparisonBar
                  label={`Level ${p.level} · @${p.username}`}
                  valueText={formatMetricValue(p.currentValue, detail.metricType)}
                  fraction={p.currentValue / leaderMax}
                  color={p.rank === 1 ? 'var(--amber)' : 'var(--primary)'}
                />
              </div>
            </div>
          ))}
        </div>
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
