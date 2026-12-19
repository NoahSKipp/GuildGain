import React, { useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { ChevronRight, Play, Plus, X } from 'lucide-react';
import type {
  CompetitionSummary,
  CompetitionTemplate,
  GuildSummary,
  PreviewXpResponse,
} from '../lib/api';
import {
  formatMetricValue,
  formatSportLabel,
  formatTimeRemaining,
  formatWinCondition,
} from '../lib/format';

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
    }) => Promise<PreviewXpResponse>;
    createCompetition: (body: {
      templateId?: string | null;
      guildId?: string | null;
      name: string;
      description?: string | null;
      sportCategory: string;
      metricType: string;
      winCondition: string;
      targetValue?: number | null;
      durationHours: number;
      saveAsTemplate?: boolean;
    }) => Promise<CompetitionSummary>;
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
                {tmpl.defaultTargetValue && (
                  <span className="tabular-mono">
                    · {formatMetricValue(tmpl.defaultTargetValue, tmpl.metricType)}
                  </span>
                )}
                <span className="tabular-mono">· {tmpl.defaultDurationHours}h</span>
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
              Launch a preset from the template library to start tracking standings.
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
                    {comp.guildName && (
                      <span className="text-xs text-ink-muted">{comp.guildName}</span>
                    )}
                  </div>
                  <div className="text-xs text-ink-secondary tabular-mono">
                    {formatWinCondition(comp.winCondition)} · {comp.participantCount} participants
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
        <CreateCompetitionModal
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

interface CreateModalProps {
  template: CompetitionTemplate | null;
  guilds: GuildSummary[];
  api: CompetitionsPageProps['api'];
  onClose: () => void;
  onCreated: (id: string) => Promise<void>;
}

const CreateCompetitionModal: React.FC<CreateModalProps> = ({
  template,
  guilds,
  api,
  onClose,
  onCreated,
}) => {
  const [name, setName] = useState(template?.name ?? '');
  const [description, setDescription] = useState(template?.description ?? '');
  const [sportCategory, setSportCategory] = useState(template?.sportCategory ?? 'RUNNING');
  const [metricType, setMetricType] = useState(template?.metricType ?? 'DISTANCE_KM');
  const [winCondition, setWinCondition] = useState(template?.winCondition ?? 'FIRST_TO_GOAL');
  const [targetValue, setTargetValue] = useState(template?.defaultTargetValue?.toString() ?? '10');
  const [durationHours, setDurationHours] = useState(template?.defaultDurationHours?.toString() ?? '168');
  const [guildId, setGuildId] = useState<string>('');
  const [saveAsTemplate, setSaveAsTemplate] = useState(false);
  const [preview, setPreview] = useState<PreviewXpResponse | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    const parsedTarget = Number(targetValue) || null;
    const parsedDuration = Math.max(0, Number(durationHours) || 0);
    api
      .previewXp({
        sportCategory,
        metricType,
        winCondition,
        targetValue: parsedTarget,
        durationHours: parsedDuration,
        activeParticipants: 4,
      })
      .then(setPreview)
      .catch(() => {});
  }, [sportCategory, metricType, winCondition, targetValue, durationHours, api]);

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setError(null);
    if (name.trim().length < 2) {
      setError('Enter a competition name (at least 2 characters).');
      return;
    }
    setSubmitting(true);
    try {
      const created = await api.createCompetition({
        templateId: template?.id ?? null,
        guildId: guildId || null,
        name: name.trim(),
        description: description.trim() || null,
        sportCategory,
        metricType,
        winCondition,
        targetValue: Number(targetValue) > 0 ? Number(targetValue) : null,
        durationHours: Math.max(1, Number(durationHours) || 168),
        saveAsTemplate,
      });
      await onCreated(created.id);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to create competition.');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div
      className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4 overflow-y-auto"
      onClick={onClose}
      role="dialog"
      aria-modal="true"
      aria-labelledby="create-comp-title"
    >
      <div
        className="gg-panel w-full max-w-lg p-6 space-y-5 my-auto"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-center justify-between gap-4">
          <h2 id="create-comp-title" className="text-lg font-semibold text-ink">
            {template ? `Launch ${template.name}` : 'Create competition'}
          </h2>
          <button type="button" className="gg-btn-ghost gg-btn-sm p-1.5" onClick={onClose} aria-label="Close">
            <X size={16} />
          </button>
        </div>

        <form className="space-y-4" onSubmit={handleSubmit} noValidate>
          <div>
            <label className="gg-label" htmlFor="comp-name">Name</label>
            <input
              id="comp-name"
              className="gg-input"
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="10K Weekend Race"
              required
              minLength={2}
            />
          </div>
          <div>
            <label className="gg-label" htmlFor="comp-desc">Description</label>
            <textarea
              id="comp-desc"
              className="gg-input"
              rows={2}
              value={description}
              onChange={(e) => setDescription(e.target.value)}
            />
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label className="gg-label" htmlFor="comp-sport">Sport category</label>
              <select
                id="comp-sport"
                className="gg-input"
                value={sportCategory}
                onChange={(e) => setSportCategory(e.target.value)}
              >
                {['RUNNING', 'WALKING', 'STRENGTH', 'CYCLING', 'SWIMMING', 'GENERAL_FITNESS'].map((s) => (
                  <option key={s} value={s}>{formatSportLabel(s)}</option>
                ))}
              </select>
            </div>
            <div>
              <label className="gg-label" htmlFor="comp-metric">Metric</label>
              <select
                id="comp-metric"
                className="gg-input"
                value={metricType}
                onChange={(e) => setMetricType(e.target.value)}
              >
                <option value="DISTANCE_KM">Distance (km)</option>
                <option value="STEPS">Steps</option>
                <option value="VOLUME_KG">Volume (kg)</option>
                <option value="ACTIVE_MINUTES">Active minutes</option>
                <option value="CALORIES_KCAL">Calories (kcal)</option>
                <option value="WORKOUT_COUNT">Workout count</option>
              </select>
            </div>
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <div>
              <label className="gg-label" htmlFor="comp-win">Win rule</label>
              <select
                id="comp-win"
                className="gg-input"
                value={winCondition}
                onChange={(e) => setWinCondition(e.target.value)}
              >
                <option value="FIRST_TO_GOAL">First to Goal</option>
                <option value="MOST_IN_TIMEFRAME">Most in Timeframe</option>
                <option value="GOAL_COMPLETION">Goal Completion</option>
              </select>
            </div>
            <div>
              <label className="gg-label" htmlFor="comp-target">Target</label>
              <input
                id="comp-target"
                className="gg-input tabular-mono"
                type="number"
                step="any"
                min={0}
                value={targetValue}
                onChange={(e) => setTargetValue(e.target.value)}
              />
            </div>
            <div>
              <label className="gg-label" htmlFor="comp-duration">Hours</label>
              <input
                id="comp-duration"
                className="gg-input tabular-mono"
                type="number"
                min={1}
                value={durationHours}
                onChange={(e) => setDurationHours(e.target.value)}
              />
            </div>
          </div>
          {guilds.length > 0 && (
            <div>
              <label className="gg-label" htmlFor="comp-guild">Guild scope</label>
              <select
                id="comp-guild"
                className="gg-input"
                value={guildId}
                onChange={(e) => setGuildId(e.target.value)}
              >
                <option value="">Friends / Open</option>
                {guilds.map((g) => (
                  <option key={g.id} value={g.id}>{g.name}</option>
                ))}
              </select>
            </div>
          )}
          <label className="flex items-center gap-2 text-xs text-ink-secondary cursor-pointer">
            <input
              type="checkbox"
              checked={saveAsTemplate}
              onChange={(e) => setSaveAsTemplate(e.target.checked)}
              className="accent-teal"
            />
            <span>Save to template library</span>
          </label>

          {preview && (
            <div className="p-3.5 rounded-md bg-subtle border border-hairline space-y-1">
              <div className="flex items-center justify-between gap-2 text-xs">
                <span className="text-ink-secondary font-medium">Estimated pool (4 players)</span>
                <span className="gg-xp-chip">{preview.poolXp} XP</span>
              </div>
              {preview.ineligibleReason ? (
                <div className="text-xs text-error">{preview.ineligibleReason}</div>
              ) : (
                <div className="text-xs tabular-mono text-ink-muted">
                  1st: {preview.payoutPreview.firstPlaceXp} XP · 2nd: {preview.payoutPreview.secondPlaceXp} XP · Effort {preview.effortScore}x
                </div>
              )}
            </div>
          )}

          {error && <div className="gg-error-banner" role="alert">{error}</div>}

          <div className="flex items-center justify-end gap-2 pt-2">
            <button type="button" className="gg-btn-ghost" onClick={onClose}>
              Cancel
            </button>
            <button type="submit" className="gg-btn-primary" disabled={submitting}>
              {submitting ? 'Starting…' : 'Start competition'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
