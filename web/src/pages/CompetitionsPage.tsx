import React, { useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { ChevronRight, Play, Plus } from 'lucide-react';
import type {
  CompetitionRulesConfig,
  CompetitionSummary,
  CompetitionTemplate,
  CreateCompetitionPayload,
  GuildSummary,
  PreviewXpResponse,
} from '../lib/api';
import {
  formatMetricValue,
  formatSportLabel,
  formatTimeRemaining,
  formatWinCondition,
} from '../lib/format';
import { ChallengeBuilderModal } from '../components/ChallengeBuilderModal';

interface CompetitionsPageProps {
  competitions: CompetitionSummary[];
  templates: CompetitionTemplate[];
  guilds: GuildSummary[];
  onRefresh: () => Promise<void>;
  api: {
    previewXp: (body: {
      sportCategory: string;
      metricType: string;
      winCondition: string;
      targetValue?: number | null;
      durationHours: number;
      activeParticipants: number;
      startTime?: string | null;
      endTime?: string | null;
      unitLabel?: string | null;
      rulesConfig?: CompetitionRulesConfig | null;
    }) => Promise<PreviewXpResponse>;
    createCompetition: (body: CreateCompetitionPayload) => Promise<CompetitionSummary>;
  };
}

export const CompetitionsPage: React.FC<CompetitionsPageProps> = ({
  competitions,
  templates,
  guilds,
  onRefresh,
  api,
}) => {
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();
  const [tab, setTab] = useState<'ACTIVE' | 'UPCOMING' | 'COMPLETED' | 'TEMPLATES'>('ACTIVE');
  const [showCreate, setShowCreate] = useState(searchParams.get('new') === '1');
  const [selectedTemplate, setSelectedTemplate] = useState<CompetitionTemplate | null>(null);

  useEffect(() => {
    if (searchParams.get('new') === '1') {
      setShowCreate(true);
      setSearchParams({}, { replace: true });
    }
  }, [searchParams, setSearchParams]);

  const openBuilder = (tmpl: CompetitionTemplate | null) => {
    setSelectedTemplate(tmpl);
    setShowCreate(true);
  };

  const filtered = competitions.filter((c) => c.status === tab);

  return (
    <div className="space-y-6">
      <header className="flex flex-col sm:flex-row sm:items-end sm:justify-between gap-4">
        <div className="space-y-1">
          <div className="text-xs font-medium uppercase tracking-[0.08em] text-ink-muted">
            Challenges
          </div>
          <h1 className="text-2xl font-semibold tracking-tight text-ink">Competitions</h1>
        </div>
        <button type="button" className="gg-btn-primary w-fit" onClick={() => openBuilder(null)}>
          <Plus size={15} />
          <span>New challenge</span>
        </button>
      </header>

      <div
        className="flex items-center gap-1 border-b border-hairline overflow-x-auto"
        role="tablist"
        aria-label="Competition views"
      >
        {(['ACTIVE', 'UPCOMING', 'COMPLETED', 'TEMPLATES'] as const).map((t) => {
          const active = tab === t;
          const label =
            t === 'TEMPLATES'
              ? `Templates (${templates.length})`
              : `${t.charAt(0) + t.slice(1).toLowerCase()} (${competitions.filter((c) => c.status === t).length})`;
          return (
            <button
              key={t}
              type="button"
              role="tab"
              aria-selected={active}
              onClick={() => setTab(t)}
              className={`px-3.5 py-2.5 text-sm font-medium border-b-2 transition-colors duration-150 ease-out whitespace-nowrap -mb-px ${
                active
                  ? 'border-teal text-ink'
                  : 'border-transparent text-ink-secondary hover:text-ink'
              }`}
            >
              {label}
            </button>
          );
        })}
      </div>

      {tab === 'TEMPLATES' ? (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          {templates.map((tmpl) => (
            <div key={tmpl.id} className="gg-panel p-5 flex flex-col justify-between gap-4">
              <div className="space-y-2">
                <div className="flex items-start justify-between gap-3">
                  <div>
                    <h2 className="text-base font-semibold text-ink">{tmpl.name}</h2>
                    <div className="text-xs text-ink-muted">
                      {tmpl.isSystemPreset ? 'System preset' : 'Saved template'}
                    </div>
                  </div>
                  <button
                    type="button"
                    className="gg-btn-subtle gg-btn-sm shrink-0"
                    onClick={() => openBuilder(tmpl)}
                  >
                    <Play size={12} />
                    Start
                  </button>
                </div>
                {tmpl.description && (
                  <p className="text-xs text-ink-secondary leading-relaxed">{tmpl.description}</p>
                )}
              </div>
              <div className="flex flex-wrap items-center gap-2 text-xs text-ink-muted">
                <span className="gg-chip">{formatSportLabel(tmpl.sportCategory)}</span>
                <span>{formatWinCondition(tmpl.winCondition)}</span>
                {tmpl.defaultTargetValue != null && (
                  <span className="tabular-mono">
                    · {formatMetricValue(tmpl.defaultTargetValue, tmpl.metricType, tmpl.unitLabel)}
                  </span>
                )}
                <span className="tabular-mono">
                  · {tmpl.defaultDurationHours >= 72
                    ? `${Math.round(tmpl.defaultDurationHours / 24)}d`
                    : `${tmpl.defaultDurationHours}h`}
                </span>
              </div>
            </div>
          ))}
        </div>
      ) : filtered.length === 0 ? (
        <div className="gg-panel p-6 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
          <div className="space-y-1">
            <h2 className="text-base font-semibold text-ink">
              No {tab.toLowerCase()} competitions
            </h2>
            <p className="text-sm text-ink-secondary">
              Launch a preset from the template library or build a custom progressive challenge.
            </p>
          </div>
          <button
            type="button"
            className="gg-btn-primary gg-btn-sm w-fit"
            onClick={() => setTab('TEMPLATES')}
          >
            Open templates
          </button>
        </div>
      ) : (
        <div className="gg-panel overflow-hidden">
          <div className="divide-y divide-hairline">
            {filtered.map((comp) => (
              <button
                key={comp.id}
                type="button"
                onClick={() => navigate(`/competitions/${comp.id}`)}
                className="w-full px-5 py-4 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3 text-left hover:bg-hover transition-colors duration-150 ease-out"
              >
                <div className="space-y-1 min-w-0">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="text-sm font-semibold text-ink truncate">{comp.name}</span>
                    <span className="gg-chip">{formatSportLabel(comp.sportCategory)}</span>
                    {comp.myIsEliminated && (
                      <span className="px-1.5 py-0.5 rounded-sm text-[11px] font-medium bg-subtle border border-hairline text-error">
                        Eliminated
                      </span>
                    )}
                    {comp.guildName && (
                      <span className="text-xs text-ink-muted">{comp.guildName}</span>
                    )}
                  </div>
                  <div className="text-xs text-ink-secondary tabular-mono">
                    {formatWinCondition(comp.winCondition)} · {comp.participantCount} participants
                    {comp.currentPeriod
                      ? ` · ${comp.currentPeriod.label}/${comp.currentPeriod.totalPeriods}`
                      : ''}
                    {comp.status === 'ACTIVE' ? ` · ${formatTimeRemaining(comp.endTime)}` : ''}
                  </div>
                </div>

                <div className="flex items-center gap-3 shrink-0">
                  <span className="gg-xp-chip">{comp.calculatedXpPool} XP</span>
                  <span
                    className={`text-xs tabular-mono font-medium min-w-[56px] text-right ${
                      comp.myRank === 1 ? 'text-amber' : 'text-ink-secondary'
                    }`}
                  >
                    {comp.joined ? (comp.myRank ? `Rank #${comp.myRank}` : 'Joined') : 'View'}
                  </span>
                  <ChevronRight size={15} className="text-ink-muted" />
                </div>
              </button>
            ))}
          </div>
        </div>
      )}

      {showCreate && (
        <ChallengeBuilderModal
          template={selectedTemplate}
          guilds={guilds}
          api={api}
          onClose={() => {
            setShowCreate(false);
            setSelectedTemplate(null);
          }}
          onCreated={async (id) => {
            setShowCreate(false);
            setSelectedTemplate(null);
            await onRefresh();
            navigate(`/competitions/${id}`);
          }}
        />
      )}
    </div>
  );
};
