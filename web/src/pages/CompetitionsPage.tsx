import React, { useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { Play, Plus, X } from 'lucide-react';
import type {
  CompetitionSummary,
  CompetitionTemplate,
  GuildSummary,
  PreviewXpResponse,
} from '../lib/api';
import {
  formatMetricValue,
  formatSportLabel,
  formatWinCondition,
  sportPillClass,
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
    <div className="stack" style={{ gap: 18 }}>
      <div className="page-header" style={{ marginBottom: 0 }}>
        <div>
          <h1 className="page-title">Competitions</h1>
          <p className="page-subtitle">Join active challenges or launch a sports preset in one click.</p>
        </div>
        <button className="btn btn-primary" onClick={() => openBuilder(null)}>
          <Plus size={16} />
          Create Competition
        </button>
      </div>

      <div className="tabs">
        {(['ACTIVE', 'UPCOMING', 'COMPLETED', 'TEMPLATES'] as const).map((t) => (
          <button
            key={t}
            className={`tab-btn ${tab === t ? 'active' : ''}`}
            onClick={() => setTab(t)}
          >
            {t === 'TEMPLATES' ? `Templates (${templates.length})` : t.charAt(0) + t.slice(1).toLowerCase()}
          </button>
        ))}
      </div>

      {tab === 'TEMPLATES' ? (
        <div className="grid-2">
          {templates.map((tmpl) => (
            <div key={tmpl.id} className="card stack" style={{ gap: 10 }}>
              <div className="row-between">
                <div>
                  <div style={{ fontWeight: 700, fontSize: 16 }}>{tmpl.name}</div>
                  <div className="small muted">
                    {tmpl.isSystemPreset ? 'System Preset' : 'Custom Template'}
                  </div>
                </div>
                <button className="btn btn-tonal btn-sm" onClick={() => openBuilder(tmpl)}>
                  <Play size={14} />
                  Use
                </button>
              </div>
              {tmpl.description && <p className="small muted" style={{ margin: 0 }}>{tmpl.description}</p>}
              <div className="row wrap" style={{ gap: 6 }}>
                <span className={`pill ${sportPillClass(tmpl.sportCategory)}`}>
                  {formatSportLabel(tmpl.sportCategory)}
                </span>
                <span className="pill" style={{ background: 'var(--surface-elevated)' }}>
                  {formatWinCondition(tmpl.winCondition)}
                </span>
                {tmpl.defaultTargetValue && (
                  <span className="small muted tnum">
                    {formatMetricValue(tmpl.defaultTargetValue, tmpl.metricType)}
                  </span>
                )}
                <span className="small muted tnum">{tmpl.defaultDurationHours}h</span>
              </div>
            </div>
          ))}
        </div>
      ) : filtered.length === 0 ? (
        <div className="card stack" style={{ alignItems: 'center', textAlign: 'center', padding: 32 }}>
          <h3 style={{ margin: 0 }}>No {tab.toLowerCase()} competitions</h3>
          <p className="small muted" style={{ margin: 0 }}>
            Start from a preset in the Template Library to kick off a challenge.
          </p>
          <button className="btn btn-primary" onClick={() => setTab('TEMPLATES')}>
            Open Templates
          </button>
        </div>
      ) : (
        <div className="grid-2">
          {filtered.map((comp) => (
            <div
              key={comp.id}
              className="card card-clickable stack"
              style={{ gap: 10 }}
              onClick={() => navigate(`/competitions/${comp.id}`)}
            >
              <div className="row-between">
                <span style={{ fontWeight: 700, fontSize: 16 }}>{comp.name}</span>
                <span className="pill pill-xp">{comp.calculatedXpPool} XP</span>
              </div>
              <div className="row wrap" style={{ gap: 6 }}>
                <span className={`pill ${sportPillClass(comp.sportCategory)}`}>
                  {formatSportLabel(comp.sportCategory)}
                </span>
                {comp.guildName && <span className="small muted">{comp.guildName}</span>}
              </div>
              <div className="row-between small muted">
                <span>
                  {formatWinCondition(comp.winCondition)} • {comp.participantCount} players
                </span>
                <span style={{ color: 'var(--primary)', fontWeight: 700 }}>
                  {comp.joined ? (comp.myRank ? `Rank #${comp.myRank}` : 'Joined') : 'View / Join'}
                </span>
              </div>
            </div>
          ))}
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
      setError(err instanceof Error ? err.message : 'Failed to create competition');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal-card" onClick={(e) => e.stopPropagation()}>
        <div className="row-between" style={{ marginBottom: 14 }}>
          <h2 style={{ margin: 0, fontSize: 20 }}>
            {template ? `Launch: ${template.name}` : 'Create Competition'}
          </h2>
          <button className="btn btn-ghost btn-sm" onClick={onClose}>
            <X size={16} />
          </button>
        </div>

        <form className="stack" onSubmit={handleSubmit}>
          <div className="field">
            <label>Name</label>
            <input className="input" value={name} onChange={(e) => setName(e.target.value)} required minLength={2} />
          </div>
          <div className="field">
            <label>Description</label>
            <textarea className="textarea" rows={2} value={description} onChange={(e) => setDescription(e.target.value)} />
          </div>
          <div className="grid-2">
            <div className="field">
              <label>Sport Category</label>
              <select className="select" value={sportCategory} onChange={(e) => setSportCategory(e.target.value)}>
                {['RUNNING', 'WALKING', 'STRENGTH', 'CYCLING', 'SWIMMING', 'GENERAL_FITNESS'].map((s) => (
                  <option key={s} value={s}>{formatSportLabel(s)}</option>
                ))}
              </select>
            </div>
            <div className="field">
              <label>Metric Type</label>
              <select className="select" value={metricType} onChange={(e) => setMetricType(e.target.value)}>
                <option value="DISTANCE_KM">Distance (km)</option>
                <option value="STEPS">Steps</option>
                <option value="VOLUME_KG">Volume (kg)</option>
                <option value="ACTIVE_MINUTES">Active Minutes</option>
                <option value="CALORIES_KCAL">Calories (kcal)</option>
                <option value="WORKOUT_COUNT">Workout Count</option>
              </select>
            </div>
          </div>
          <div className="grid-3">
            <div className="field">
              <label>Win Condition</label>
              <select className="select" value={winCondition} onChange={(e) => setWinCondition(e.target.value)}>
                <option value="FIRST_TO_GOAL">First to Goal</option>
                <option value="MOST_IN_TIMEFRAME">Most in Timeframe</option>
                <option value="GOAL_COMPLETION">Goal Completion</option>
              </select>
            </div>
            <div className="field">
              <label>Target Value</label>
              <input className="input" type="number" step="any" min={0} value={targetValue} onChange={(e) => setTargetValue(e.target.value)} />
            </div>
            <div className="field">
              <label>Duration (hrs)</label>
              <input className="input" type="number" min={1} value={durationHours} onChange={(e) => setDurationHours(e.target.value)} />
            </div>
          </div>
          {guilds.length > 0 && (
            <div className="field">
              <label>Guild Scope (optional)</label>
              <select className="select" value={guildId} onChange={(e) => setGuildId(e.target.value)}>
                <option value="">Friends / Open</option>
                {guilds.map((g) => (
                  <option key={g.id} value={g.id}>{g.name}</option>
                ))}
              </select>
            </div>
          )}
          <label className="row small" style={{ cursor: 'pointer' }}>
            <input type="checkbox" checked={saveAsTemplate} onChange={(e) => setSaveAsTemplate(e.target.checked)} />
            Save to Template Library for one-tap reuse
          </label>

          {preview && (
            <div className="card card-compact stack" style={{ background: 'var(--surface)', boxShadow: 'none', gap: 4 }}>
              <div className="row-between">
                <span className="small" style={{ fontWeight: 700 }}>Estimated XP Pool (4 players)</span>
                <span className="pill pill-xp">{preview.poolXp} XP</span>
              </div>
              {preview.ineligibleReason ? (
                <span className="small" style={{ color: 'var(--coral)' }}>{preview.ineligibleReason}</span>
              ) : (
                <span className="small muted tnum">
                  1st: {preview.payoutPreview.firstPlaceXp} XP • 2nd: {preview.payoutPreview.secondPlaceXp} XP • Effort {preview.effortScore}×
                </span>
              )}
            </div>
          )}

          {error && <div className="error-banner">{error}</div>}
          <div className="row" style={{ justifyContent: 'flex-end' }}>
            <button type="button" className="btn btn-ghost" onClick={onClose}>Cancel</button>
            <button type="submit" className="btn btn-primary" disabled={submitting || name.trim().length < 2}>
              {submitting ? 'Starting…' : 'Start Competition'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
