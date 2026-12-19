import React, { useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { ChevronRight, Plus } from 'lucide-react';
import type {
  CompetitionRulesConfig,
  CompetitionSummary,
  CompetitionTemplate,
  CreateCompetitionPayload,
  GuildSummary,
  PreviewXpResponse,
  WeekStartDay,
} from '../lib/api';
import {
  formatSportLabel,
  formatTimeRemaining,
  formatWinCondition,
} from '../lib/format';
import { ChallengeBuilderModal } from '../components/ChallengeBuilderModal';
import { SportPosterCard } from '../components/ExpressiveVisuals';

interface CompetitionsPageProps {
  competitions: CompetitionSummary[];
  templates: CompetitionTemplate[];
  guilds: GuildSummary[];
  weekStartsOn?: WeekStartDay;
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
  weekStartsOn = 'MONDAY',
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
        className="flex items-center gap-2 overflow-x-auto pb-1"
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
              className={`px-4 py-2 text-sm font-semibold rounded-full transition-colors duration-150 ease-out whitespace-nowrap ${
                active
                  ? 'bg-teal-soft text-teal'
                  : 'bg-surface text-ink-secondary hover:text-ink'
              }`}
            >
              {label}
            </button>
          );
        })}
      </div>

      {tab === 'TEMPLATES' ? (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
          {templates.map((tmpl) => (
            <SportPosterCard
              key={tmpl.id}
              template={tmpl}
              onStart={() => openBuilder(tmpl)}
            />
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
          weekStartsOn={weekStartsOn}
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
