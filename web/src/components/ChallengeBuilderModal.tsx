import React, { useEffect, useMemo, useState } from 'react';
import { Plus, Trash2, X } from 'lucide-react';
import type {
  CompetitionRulesConfig,
  CompetitionSummary,
  CompetitionTemplate,
  CreateCompetitionPayload,
  GuildSummary,
  MetricWeightConfig,
  PreviewXpResponse,
  WeekStartDay,
} from '../lib/api';
import {
  formatMetricLabel,
  formatMetricValue,
  formatSportLabel,
  getOrderedWeekdays,
} from '../lib/format';

interface ChallengeBuilderModalProps {
  template: CompetitionTemplate | null;
  guilds: GuildSummary[];
  weekStartsOn?: WeekStartDay;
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
  onClose: () => void;
  onCreated: (id: string) => Promise<void>;
}

const METRIC_OPTIONS = [
  'DISTANCE_KM',
  'STEPS',
  'VOLUME_KG',
  'REPS',
  'DURATION_SECONDS',
  'ACTIVE_MINUTES',
  'CALORIES_KCAL',
  'WORKOUT_COUNT',
  'CUSTOM_POINTS',
];

function toDateInputValue(d: Date): string {
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
}

export const ChallengeBuilderModal: React.FC<ChallengeBuilderModalProps> = ({
  template,
  guilds,
  weekStartsOn = 'MONDAY',
  api,
  onClose,
  onCreated,
}) => {
  const weekdayOptions = useMemo(() => getOrderedWeekdays(weekStartsOn), [weekStartsOn]);
  const initRules = template?.rulesConfig ?? null;

  const [name, setName] = useState(template?.name ?? '');
  const [description, setDescription] = useState(template?.description ?? '');
  const [sportCategory, setSportCategory] = useState(template?.sportCategory ?? 'RUNNING');
  const [metricType, setMetricType] = useState(template?.metricType ?? 'DISTANCE_KM');
  const [winCondition, setWinCondition] = useState(template?.winCondition ?? 'FIRST_TO_GOAL');
  const [targetValue, setTargetValue] = useState(
    template?.defaultTargetValue != null ? String(template.defaultTargetValue) : '10',
  );
  const [unitLabel, setUnitLabel] = useState(template?.unitLabel ?? initRules?.unitLabel ?? '');
  const [exerciseFilter, setExerciseFilter] = useState(initRules?.exerciseFilter ?? '');
  const [guildId, setGuildId] = useState('');
  const [saveAsTemplate, setSaveAsTemplate] = useState(false);

  // Schedule mode: duration hours or exact calendar dates (e.g. Jan 1 -> Dec 31)
  const [dateMode, setDateMode] = useState<'duration' | 'dates'>('duration');
  const [durationHours, setDurationHours] = useState(
    template?.defaultDurationHours != null ? String(template.defaultDurationHours) : '168',
  );
  const [startDate, setStartDate] = useState(() => toDateInputValue(new Date()));
  const [endDate, setEndDate] = useState(() =>
    toDateInputValue(new Date(Date.now() + 364 * 86_400_000)),
  );

  // Composable rules
  const [cadence, setCadence] = useState<'NONE' | 'DAILY' | 'WEEKLY' | 'CUSTOM_DAYS'>(
    initRules?.cadence ?? 'NONE',
  );
  const [customPeriodDays, setCustomPeriodDays] = useState(
    String(initRules?.customPeriodDays ?? 3),
  );
  const [activeDays, setActiveDays] = useState<number[]>(
    initRules?.activeDaysOfWeek ?? [1, 2, 3, 4, 5, 6, 7],
  );
  const [progType, setProgType] = useState<'FIXED' | 'LINEAR' | 'STEP_UP' | 'MULTIPLICATIVE'>(
    initRules?.progression?.type === 'LINEAR' ||
      initRules?.progression?.type === 'STEP_UP' ||
      initRules?.progression?.type === 'MULTIPLICATIVE' ||
      initRules?.progression?.type === 'FIXED'
      ? initRules.progression.type
      : 'FIXED',
  );
  const [baseTarget, setBaseTarget] = useState(
    String(initRules?.progression?.baseTarget ?? 1),
  );
  const [increment, setIncrement] = useState(String(initRules?.progression?.increment ?? 1));
  const [everyNPeriods, setEveryNPeriods] = useState(
    String(initRules?.progression?.everyNPeriods ?? 7),
  );
  const [multiplier, setMultiplier] = useState(
    String(initRules?.progression?.multiplier ?? 1.05),
  );
  const [maxTarget, setMaxTarget] = useState(
    initRules?.progression?.maxTarget != null ? String(initRules.progression.maxTarget) : '',
  );
  const [carryOverMode, setCarryOverMode] = useState<'NONE' | 'BANK_SURPLUS' | 'ROLLOVER_DEFICIT'>(
    initRules?.carryOverMode ?? 'NONE',
  );
  const initDqThreshold =
    initRules?.maxMissedDays ??
    (initRules?.eliminateOnMiss || template?.winCondition === 'LAST_STANDING'
      ? (initRules?.gracePeriods ?? 0) + 1
      : null);
  const [dqEnabled, setDqEnabled] = useState(
    initDqThreshold != null || template?.winCondition === 'LAST_STANDING',
  );
  const [maxMissedDays, setMaxMissedDays] = useState(String(initDqThreshold ?? 3));
  const [missCountMode, setMissCountMode] = useState<'TOTAL' | 'CONSECUTIVE'>(
    initRules?.missCountMode ?? 'TOTAL',
  );
  const [dailyCap, setDailyCap] = useState(
    initRules?.dailyCap != null ? String(initRules.dailyCap) : '',
  );
  const [weekendMultiplier, setWeekendMultiplier] = useState(
    initRules?.weekendMultiplier != null ? String(initRules.weekendMultiplier) : '',
  );
  const [metricWeights, setMetricWeights] = useState<MetricWeightConfig[]>(
    initRules?.metricWeights ?? [
      { metricType: 'DISTANCE_KM', pointsPerUnit: 10 },
      { metricType: 'STEPS', pointsPerUnit: 0.002 },
      { metricType: 'REPS', pointsPerUnit: 0.5 },
    ],
  );

  const [preview, setPreview] = useState<PreviewXpResponse | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  function applyRecipe(kind: 'pushups365' | 'burpeeSurvival' | 'decathlon') {
    setError(null);
    if (kind === 'pushups365') {
      setName('365 Progressive Pushups');
      setDescription('Start with 1 pushup on Jan 1 and add +1 every day all year.');
      setSportCategory('STRENGTH');
      setMetricType('REPS');
      setWinCondition('DAILY_QUOTA_STREAK');
      setUnitLabel('pushups');
      setExerciseFilter('Pushups');
      setDateMode('dates');
      setStartDate('2027-01-01');
      setEndDate('2027-12-31');
      setCadence('DAILY');
      setActiveDays([1, 2, 3, 4, 5, 6, 7]);
      setProgType('LINEAR');
      setBaseTarget('1');
      setIncrement('1');
      setMaxTarget('');
      setCarryOverMode('NONE');
      setDqEnabled(false);
      setMaxMissedDays('4');
      setMissCountMode('TOTAL');
    } else if (kind === 'burpeeSurvival') {
      setName('Burpee Survival Ladder');
      setDescription('10 burpees Day 1, +5/day. Exceed 1 grace day and you are out.');
      setSportCategory('GENERAL_FITNESS');
      setMetricType('REPS');
      setWinCondition('LAST_STANDING');
      setUnitLabel('burpees');
      setExerciseFilter('Burpees');
      setDateMode('duration');
      setDurationHours('696');
      setCadence('DAILY');
      setActiveDays([1, 2, 3, 4, 5, 6, 7]);
      setProgType('LINEAR');
      setBaseTarget('10');
      setIncrement('5');
      setMaxTarget('');
      setCarryOverMode('NONE');
      setDqEnabled(true);
      setMaxMissedDays('2');
      setMissCountMode('TOTAL');
    } else {
      setName('All-Sport Guild Decathlon');
      setDescription('Mix running, steps, lifting, and reps with 1.5x weekends and 250 pt cap.');
      setSportCategory('GENERAL_FITNESS');
      setMetricType('CUSTOM_POINTS');
      setWinCondition('MULTI_METRIC_POINTS');
      setUnitLabel('pts');
      setExerciseFilter('');
      setDateMode('duration');
      setDurationHours('336');
      setTargetValue('1500');
      setCadence('NONE');
      setDqEnabled(false);
      setMaxMissedDays('3');
      setMissCountMode('TOTAL');
      setDailyCap('250');
      setWeekendMultiplier('1.5');
      setMetricWeights([
        { metricType: 'DISTANCE_KM', pointsPerUnit: 10 },
        { metricType: 'STEPS', pointsPerUnit: 0.002 },
        { metricType: 'VOLUME_KG', pointsPerUnit: 0.01 },
        { metricType: 'REPS', pointsPerUnit: 0.5 },
        { metricType: 'ACTIVE_MINUTES', pointsPerUnit: 1 },
      ]);
    }
  }

  const resolvedTimes = useMemo(() => {
    if (dateMode === 'dates' && startDate && endDate) {
      const s = new Date(`${startDate}T00:00:00.000Z`);
      const e = new Date(`${endDate}T23:59:59.000Z`);
      const hours = Math.max(0, Math.round((e.getTime() - s.getTime()) / 3_600_000));
      return { startTime: s.toISOString(), endTime: e.toISOString(), durationHours: hours };
    }
    const hrs = Math.max(1, Number(durationHours) || 168);
    const s = new Date();
    const e = new Date(s.getTime() + hrs * 3_600_000);
    return { startTime: s.toISOString(), endTime: e.toISOString(), durationHours: hrs };
  }, [dateMode, startDate, endDate, durationHours]);

  const builtRulesConfig = useMemo<CompetitionRulesConfig | null>(() => {
    const usesCadence =
      cadence !== 'NONE' ||
      winCondition === 'DAILY_QUOTA_STREAK' ||
      winCondition === 'LAST_STANDING';
    const hasWeights = winCondition === 'MULTI_METRIC_POINTS';
    const effectiveDq = winCondition === 'LAST_STANDING' || dqEnabled;
    const hasExtras = Boolean(
      unitLabel.trim() ||
        exerciseFilter.trim() ||
        dailyCap.trim() ||
        weekendMultiplier.trim() ||
        effectiveDq,
    );
    if (!usesCadence && !hasWeights && !hasExtras) return null;

    const tz = Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC';
    const effectiveCadence = usesCadence && cadence === 'NONE' ? 'DAILY' : cadence;
    const resolvedMaxMissed = effectiveDq
      ? Math.max(1, Math.min(365, Math.floor(Number(maxMissedDays) || 3)))
      : undefined;

    return {
      version: 1,
      unitLabel: unitLabel.trim() || undefined,
      exerciseFilter: exerciseFilter.trim() || undefined,
      timezone: tz,
      cadence: effectiveCadence,
      customPeriodDays:
        effectiveCadence === 'CUSTOM_DAYS'
          ? Math.max(1, Math.min(90, Number(customPeriodDays) || 3))
          : undefined,
      activeDaysOfWeek:
        effectiveCadence === 'DAILY' && activeDays.length > 0 && activeDays.length < 7
          ? activeDays
          : undefined,
      progression:
        effectiveCadence !== 'NONE'
          ? {
              type: progType,
              baseTarget: Math.max(0.1, Number(baseTarget) || 1),
              increment:
                progType === 'LINEAR' || progType === 'STEP_UP'
                  ? Number(increment) || 0
                  : undefined,
              everyNPeriods:
                progType === 'STEP_UP' ? Math.max(1, Number(everyNPeriods) || 7) : undefined,
              multiplier:
                progType === 'MULTIPLICATIVE' ? Math.max(0.1, Number(multiplier) || 1.05) : undefined,
              maxTarget: Number(maxTarget) > 0 ? Number(maxTarget) : undefined,
            }
          : undefined,
      carryOverMode,
      dailyCap: Number(dailyCap) > 0 ? Number(dailyCap) : undefined,
      gracePeriods:
        resolvedMaxMissed != null ? Math.max(0, Math.min(30, resolvedMaxMissed - 1)) : 0,
      eliminateOnMiss: effectiveDq,
      maxMissedDays: resolvedMaxMissed,
      missCountMode,
      weekendMultiplier:
        Number(weekendMultiplier) > 0 ? Number(weekendMultiplier) : undefined,
      metricWeights: hasWeights
        ? metricWeights.filter((w) => w.pointsPerUnit > 0)
        : undefined,
    };
  }, [
    cadence,
    winCondition,
    unitLabel,
    exerciseFilter,
    customPeriodDays,
    activeDays,
    progType,
    baseTarget,
    increment,
    everyNPeriods,
    multiplier,
    maxTarget,
    carryOverMode,
    dailyCap,
    dqEnabled,
    maxMissedDays,
    missCountMode,
    weekendMultiplier,
    metricWeights,
  ]);

  useEffect(() => {
    const timer = setTimeout(() => {
      api
        .previewXp({
          sportCategory,
          metricType,
          winCondition,
          targetValue: Number(targetValue) > 0 ? Number(targetValue) : null,
          durationHours: resolvedTimes.durationHours,
          activeParticipants: 4,
          startTime: resolvedTimes.startTime,
          endTime: resolvedTimes.endTime,
          unitLabel: unitLabel.trim() || null,
          rulesConfig: builtRulesConfig,
        })
        .then(setPreview)
        .catch(() => {});
    }, 180);
    return () => clearTimeout(timer);
  }, [sportCategory, metricType, winCondition, targetValue, unitLabel, resolvedTimes, builtRulesConfig, api]);

  function toggleWeekday(day: number) {
    setActiveDays((prev) => {
      if (prev.includes(day)) {
        return prev.length > 1 ? prev.filter((d) => d !== day) : prev;
      }
      return [...prev, day].sort((a, b) => a - b);
    });
  }

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setError(null);
    if (name.trim().length < 2) {
      setError('Enter a challenge name (at least 2 characters).');
      return;
    }
    if (dateMode === 'dates' && resolvedTimes.durationHours < 1) {
      setError('End date must be after start date.');
      return;
    }

    setSubmitting(true);
    try {
      const payload: CreateCompetitionPayload = {
        templateId: template?.id ?? null,
        guildId: guildId || null,
        name: name.trim(),
        description: description.trim() || null,
        sportCategory,
        metricType,
        winCondition,
        targetValue:
          cadence === 'NONE' && Number(targetValue) > 0 ? Number(targetValue) : null,
        unitLabel: unitLabel.trim() || null,
        rulesConfig: builtRulesConfig,
        ...(dateMode === 'dates'
          ? { startTime: resolvedTimes.startTime, endTime: resolvedTimes.endTime }
          : { durationHours: Math.max(1, Number(durationHours) || 168) }),
        saveAsTemplate,
      };
      const created = await api.createCompetition(payload);
      await onCreated(created.id);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to create challenge.');
    } finally {
      setSubmitting(false);
    }
  }

  const showCadencePanel =
    cadence !== 'NONE' ||
    winCondition === 'DAILY_QUOTA_STREAK' ||
    winCondition === 'LAST_STANDING';

  return (
    <div
      className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4 overflow-y-auto"
      onClick={onClose}
      role="dialog"
      aria-modal="true"
      aria-labelledby="challenge-builder-title"
    >
      <div
        className="gg-panel w-full max-w-3xl p-6 space-y-5 my-auto max-h-[92vh] overflow-y-auto"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-start justify-between gap-4">
          <div className="space-y-1">
            <h2 id="challenge-builder-title" className="text-lg font-semibold text-ink">
              {template ? `Launch ${template.name}` : 'Custom challenge builder'}
            </h2>
            <p className="text-xs text-ink-secondary">
              Build standard races, year-long progressive ladders, survival challenges, or weighted multi-sport scoring.
            </p>
          </div>
          <button
            type="button"
            className="gg-btn-ghost gg-btn-sm p-1.5"
            onClick={onClose}
            aria-label="Close builder"
          >
            <X size={16} />
          </button>
        </div>

        {/* One-tap recipes */}
        <div className="flex flex-wrap items-center gap-2 pb-3 border-b border-hairline">
          <span className="text-xs text-ink-muted mr-1">Recipes:</span>
          <button
            type="button"
            className="gg-btn-secondary gg-btn-sm"
            onClick={() => applyRecipe('pushups365')}
          >
            365 Pushups (+1/day)
          </button>
          <button
            type="button"
            className="gg-btn-secondary gg-btn-sm"
            onClick={() => applyRecipe('burpeeSurvival')}
          >
            Burpee Survival
          </button>
          <button
            type="button"
            className="gg-btn-secondary gg-btn-sm"
            onClick={() => applyRecipe('decathlon')}
          >
            All-Sport Decathlon
          </button>
        </div>

        <form className="space-y-5" onSubmit={handleSubmit} noValidate>
          <div className="grid grid-cols-1 lg:grid-cols-[minmax(0,62fr)_minmax(0,38fr)] gap-5 items-start">
            {/* Left column: rules configuration */}
            <div className="space-y-4">
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <div className="sm:col-span-2">
                  <label className="gg-label" htmlFor="cb-name">Name</label>
                  <input
                    id="cb-name"
                    className="gg-input"
                    value={name}
                    onChange={(e) => setName(e.target.value)}
                    placeholder="Year of Pushups"
                    required
                  />
                </div>
                <div className="sm:col-span-2">
                  <label className="gg-label" htmlFor="cb-desc">Description</label>
                  <textarea
                    id="cb-desc"
                    className="gg-input"
                    rows={2}
                    value={description}
                    onChange={(e) => setDescription(e.target.value)}
                  />
                </div>
                <div>
                  <label className="gg-label" htmlFor="cb-sport">Sport</label>
                  <select
                    id="cb-sport"
                    className="gg-input"
                    value={sportCategory}
                    onChange={(e) => setSportCategory(e.target.value)}
                  >
                    {['RUNNING', 'WALKING', 'STRENGTH', 'CYCLING', 'SWIMMING', 'GENERAL_FITNESS'].map(
                      (s) => (
                        <option key={s} value={s}>{formatSportLabel(s)}</option>
                      ),
                    )}
                  </select>
                </div>
                <div>
                  <label className="gg-label" htmlFor="cb-metric">Primary metric</label>
                  <select
                    id="cb-metric"
                    className="gg-input"
                    value={metricType}
                    onChange={(e) => setMetricType(e.target.value)}
                  >
                    {METRIC_OPTIONS.map((m) => (
                      <option key={m} value={m}>{formatMetricLabel(m)}</option>
                    ))}
                  </select>
                </div>
                <div>
                  <label className="gg-label" htmlFor="cb-win">Win rule</label>
                  <select
                    id="cb-win"
                    className="gg-input"
                    value={winCondition}
                    onChange={(e) => {
                      const next = e.target.value;
                      setWinCondition(next);
                      if (
                        (next === 'DAILY_QUOTA_STREAK' || next === 'LAST_STANDING') &&
                        cadence === 'NONE'
                      ) {
                        setCadence('DAILY');
                      }
                      if (next === 'MULTI_METRIC_POINTS') {
                        setMetricType('CUSTOM_POINTS');
                        if (!unitLabel) setUnitLabel('pts');
                      }
                    }}
                  >
                    <option value="FIRST_TO_GOAL">First to Goal</option>
                    <option value="MOST_IN_TIMEFRAME">Most in Timeframe</option>
                    <option value="GOAL_COMPLETION">Goal Completion</option>
                    <option value="DAILY_QUOTA_STREAK">Daily Quota Streak</option>
                    <option value="LAST_STANDING">Last Standing (Survival)</option>
                    <option value="MULTI_METRIC_POINTS">Multi-Metric Points</option>
                  </select>
                </div>
                <div>
                  <label className="gg-label" htmlFor="cb-unit">Custom unit label</label>
                  <input
                    id="cb-unit"
                    className="gg-input"
                    value={unitLabel}
                    onChange={(e) => setUnitLabel(e.target.value)}
                    placeholder="pushups, plank s, pts"
                  />
                </div>
                <div>
                  <label className="gg-label" htmlFor="cb-exercise">Exercise filter (optional)</label>
                  <input
                    id="cb-exercise"
                    className="gg-input"
                    value={exerciseFilter}
                    onChange={(e) => setExerciseFilter(e.target.value)}
                    placeholder="Pushups, Burpees, Squats"
                  />
                </div>
                <div>
                  <label className="gg-label" htmlFor="cb-guild">Guild scope</label>
                  <select
                    id="cb-guild"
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
              </div>

              {/* Date Range / Duration */}
              <div className="p-3.5 rounded-md bg-subtle border border-hairline space-y-3">
                <div className="flex items-center justify-between gap-2">
                  <span className="text-xs font-medium text-ink">Timeframe</span>
                  <div className="flex items-center gap-1 text-xs">
                    <button
                      type="button"
                      className={`px-2 py-1 rounded-sm ${
                        dateMode === 'duration' ? 'bg-surface text-ink border border-hairline' : 'text-ink-muted'
                      }`}
                      onClick={() => setDateMode('duration')}
                    >
                      Duration
                    </button>
                    <button
                      type="button"
                      className={`px-2 py-1 rounded-sm ${
                        dateMode === 'dates' ? 'bg-surface text-ink border border-hairline' : 'text-ink-muted'
                      }`}
                      onClick={() => setDateMode('dates')}
                    >
                      Exact dates
                    </button>
                  </div>
                </div>

                {dateMode === 'duration' ? (
                  <div className="space-y-2">
                    <div className="flex flex-wrap gap-1.5">
                      {[
                        { label: '48h', hrs: '48' },
                        { label: '7d', hrs: '168' },
                        { label: '14d', hrs: '336' },
                        { label: '30d', hrs: '696' },
                        { label: '365d', hrs: '8736' },
                      ].map((p) => (
                        <button
                          key={p.hrs}
                          type="button"
                          onClick={() => setDurationHours(p.hrs)}
                          className={`px-2.5 py-1 rounded-sm text-xs tabular-mono border transition-colors ${
                            durationHours === p.hrs
                              ? 'bg-teal-soft text-teal border-teal-border'
                              : 'bg-surface text-ink-secondary border-hairline hover:text-ink'
                          }`}
                        >
                          {p.label}
                        </button>
                      ))}
                    </div>
                    <div className="grid grid-cols-2 gap-3">
                      <div>
                        <label className="gg-label" htmlFor="cb-hrs">Hours</label>
                        <input
                          id="cb-hrs"
                          className="gg-input tabular-mono"
                          type="number"
                          min={1}
                          max={8784}
                          value={durationHours}
                          onChange={(e) => setDurationHours(e.target.value)}
                        />
                      </div>
                      {!showCadencePanel && (
                        <div>
                          <label className="gg-label" htmlFor="cb-target">Total target</label>
                          <input
                            id="cb-target"
                            className="gg-input tabular-mono"
                            type="number"
                            step="any"
                            value={targetValue}
                            onChange={(e) => setTargetValue(e.target.value)}
                          />
                        </div>
                      )}
                    </div>
                  </div>
                ) : (
                  <div className="grid grid-cols-2 gap-3">
                    <div>
                      <label className="gg-label" htmlFor="cb-start">Start date</label>
                      <input
                        id="cb-start"
                        type="date"
                        className="gg-input tabular-mono"
                        value={startDate}
                        onChange={(e) => setStartDate(e.target.value)}
                      />
                    </div>
                    <div>
                      <label className="gg-label" htmlFor="cb-end">End date</label>
                      <input
                        id="cb-end"
                        type="date"
                        className="gg-input tabular-mono"
                        value={endDate}
                        onChange={(e) => setEndDate(e.target.value)}
                      />
                    </div>
                  </div>
                )}
              </div>

              {/* Cadence & Progression */}
              <div className="p-3.5 rounded-md bg-subtle border border-hairline space-y-3">
                <div className="grid grid-cols-2 gap-3">
                  <div>
                    <label className="gg-label" htmlFor="cb-cadence">Cadence</label>
                    <select
                      id="cb-cadence"
                      className="gg-input"
                      value={cadence}
                      onChange={(e) =>
                        setCadence(e.target.value as 'NONE' | 'DAILY' | 'WEEKLY' | 'CUSTOM_DAYS')
                      }
                    >
                      <option value="NONE">Single timeframe</option>
                      <option value="DAILY">Daily quota</option>
                      <option value="WEEKLY">Weekly quota</option>
                      <option value="CUSTOM_DAYS">Every N days</option>
                    </select>
                  </div>
                  {cadence === 'CUSTOM_DAYS' && (
                    <div>
                      <label className="gg-label" htmlFor="cb-custom-days">Days per period</label>
                      <input
                        id="cb-custom-days"
                        type="number"
                        min={1}
                        max={90}
                        className="gg-input tabular-mono"
                        value={customPeriodDays}
                        onChange={(e) => setCustomPeriodDays(e.target.value)}
                      />
                    </div>
                  )}
                </div>

                {cadence === 'DAILY' && (
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-xs text-ink-secondary">Active days</span>
                    <div className="flex gap-1">
                      {weekdayOptions.map((w) => {
                        const on = activeDays.includes(w.day);
                        return (
                          <button
                            key={w.day}
                            type="button"
                            title={w.label}
                            onClick={() => toggleWeekday(w.day)}
                            className={`w-7 h-7 rounded-sm text-xs font-medium tabular-mono border ${
                              on
                                ? 'bg-teal-soft text-teal border-teal-border'
                                : 'bg-surface text-ink-muted border-hairline'
                            }`}
                          >
                            {w.short}
                          </button>
                        );
                      })}
                    </div>
                  </div>
                )}

                {showCadencePanel && (
                  <>
                    <div className="grid grid-cols-2 sm:grid-cols-4 gap-2.5">
                      <div className="col-span-2">
                        <label className="gg-label" htmlFor="cb-prog">Progression</label>
                        <select
                          id="cb-prog"
                          className="gg-input"
                          value={progType}
                          onChange={(e) =>
                            setProgType(
                              e.target.value as 'FIXED' | 'LINEAR' | 'STEP_UP' | 'MULTIPLICATIVE',
                            )
                          }
                        >
                          <option value="FIXED">Fixed each period</option>
                          <option value="LINEAR">Linear (+step/period)</option>
                          <option value="STEP_UP">Step-up (+step every N)</option>
                          <option value="MULTIPLICATIVE">Compound (×factor)</option>
                        </select>
                      </div>
                      <div>
                        <label className="gg-label" htmlFor="cb-base">Start target</label>
                        <input
                          id="cb-base"
                          type="number"
                          step="any"
                          className="gg-input tabular-mono"
                          value={baseTarget}
                          onChange={(e) => setBaseTarget(e.target.value)}
                        />
                      </div>
                      {(progType === 'LINEAR' || progType === 'STEP_UP') && (
                        <div>
                          <label className="gg-label" htmlFor="cb-inc">+ Increment</label>
                          <input
                            id="cb-inc"
                            type="number"
                            step="any"
                            className="gg-input tabular-mono"
                            value={increment}
                            onChange={(e) => setIncrement(e.target.value)}
                          />
                        </div>
                      )}
                      {progType === 'MULTIPLICATIVE' && (
                        <div>
                          <label className="gg-label" htmlFor="cb-mult">× Factor</label>
                          <input
                            id="cb-mult"
                            type="number"
                            step="0.01"
                            className="gg-input tabular-mono"
                            value={multiplier}
                            onChange={(e) => setMultiplier(e.target.value)}
                          />
                        </div>
                      )}
                    </div>

                    <div className="grid grid-cols-2 sm:grid-cols-3 gap-2.5">
                      {progType === 'STEP_UP' && (
                        <div>
                          <label className="gg-label" htmlFor="cb-every">Every N periods</label>
                          <input
                            id="cb-every"
                            type="number"
                            min={1}
                            className="gg-input tabular-mono"
                            value={everyNPeriods}
                            onChange={(e) => setEveryNPeriods(e.target.value)}
                          />
                        </div>
                      )}
                      <div>
                        <label className="gg-label" htmlFor="cb-carry">Carryover</label>
                        <select
                          id="cb-carry"
                          className="gg-input"
                          value={carryOverMode}
                          onChange={(e) =>
                            setCarryOverMode(
                              e.target.value as 'NONE' | 'BANK_SURPLUS' | 'ROLLOVER_DEFICIT',
                            )
                          }
                        >
                          <option value="NONE">Strict reset</option>
                          <option value="BANK_SURPLUS">Bank surplus</option>
                          <option value="ROLLOVER_DEFICIT">Rollover deficit</option>
                        </select>
                      </div>
                      <div>
                        <label className="gg-label" htmlFor="cb-max">Max cap / period</label>
                        <input
                          id="cb-max"
                          type="number"
                          placeholder="None"
                          className="gg-input tabular-mono"
                          value={maxTarget}
                          onChange={(e) => setMaxTarget(e.target.value)}
                        />
                      </div>
                    </div>
                  </>
                )}
              </div>

              {/* Inactivity / Missed-Day Disqualification (available for ALL win conditions) */}
              {(() => {
                const lockedOn = winCondition === 'LAST_STANDING';
                const activeDq = lockedOn || dqEnabled;
                const parsedLimit = Math.max(1, Math.min(365, Math.floor(Number(maxMissedDays) || 3)));
                const allowedBefore = Math.max(0, parsedLimit - 1);
                const isPeriodUnit = cadence === 'WEEKLY' || cadence === 'CUSTOM_DAYS';
                const unitLabelShort =
                  cadence === 'WEEKLY' ? 'weeks' : cadence === 'CUSTOM_DAYS' ? 'periods' : 'days';
                const unitSingular =
                  cadence === 'WEEKLY' ? 'week' : cadence === 'CUSTOM_DAYS' ? 'period' : 'day';
                return (
                  <div className="p-3.5 rounded-md bg-subtle border border-hairline space-y-3">
                    <div className="flex items-start justify-between gap-3">
                      <div>
                        <div className="text-xs font-medium text-ink">
                          Disqualification (missed {unitLabelShort})
                        </div>
                        <p className="text-[11px] text-ink-muted mt-0.5">
                          {lockedOn
                            ? 'Required for Last Standing challenges.'
                            : 'Optionally disqualify players who miss too many days without logging.'}
                        </p>
                      </div>
                      <label className="inline-flex items-center gap-2 text-xs text-ink-secondary cursor-pointer shrink-0">
                        <input
                          type="checkbox"
                          checked={activeDq}
                          disabled={lockedOn}
                          onChange={(e) => setDqEnabled(e.target.checked)}
                          className="accent-teal"
                        />
                        <span>{activeDq ? 'Enabled' : 'Off'}</span>
                      </label>
                    </div>

                    {activeDq && (
                      <div className="space-y-3 pt-1">
                        <div className="flex flex-wrap items-center gap-2">
                          <span className="text-xs text-ink-secondary mr-1">Missed limit:</span>
                          {[1, 2, 3, 5, 7].map((n) => {
                            const selected = String(n) === maxMissedDays;
                            return (
                              <button
                                key={n}
                                type="button"
                                onClick={() => setMaxMissedDays(String(n))}
                                className={`px-2.5 py-1 rounded-sm text-xs font-medium tabular-mono border ${
                                  selected
                                    ? 'bg-teal-soft text-teal border-teal-border'
                                    : 'bg-surface text-ink-secondary border-hairline hover:text-ink'
                                }`}
                              >
                                {n}
                              </button>
                            );
                          })}
                          <input
                            id="cb-max-missed"
                            type="number"
                            min={1}
                            max={365}
                            aria-label="Custom missed days limit"
                            className="gg-input tabular-mono w-20 py-1 text-xs"
                            value={maxMissedDays}
                            onChange={(e) => setMaxMissedDays(e.target.value)}
                          />
                        </div>

                        <div className="flex items-center gap-2">
                          <span className="text-xs text-ink-secondary mr-1">Count mode:</span>
                          <div className="inline-flex rounded-sm border border-hairline overflow-hidden bg-surface">
                            <button
                              type="button"
                              onClick={() => setMissCountMode('TOTAL')}
                              className={`px-3 py-1.5 text-xs font-medium transition-colors ${
                                missCountMode === 'TOTAL'
                                  ? 'bg-teal-soft text-teal'
                                  : 'text-ink-secondary hover:text-ink'
                              }`}
                            >
                              Total
                            </button>
                            <button
                              type="button"
                              onClick={() => setMissCountMode('CONSECUTIVE')}
                              className={`px-3 py-1.5 text-xs font-medium border-l border-hairline transition-colors ${
                                missCountMode === 'CONSECUTIVE'
                                  ? 'bg-teal-soft text-teal'
                                  : 'text-ink-secondary hover:text-ink'
                              }`}
                            >
                              In a row
                            </button>
                          </div>
                        </div>

                        <p className="text-[11px] text-ink-muted leading-relaxed">
                          {showCadencePanel && isPeriodUnit
                            ? `Missing ${parsedLimit} ${parsedLimit === 1 ? unitSingular : unitLabelShort} ${
                                missCountMode === 'CONSECUTIVE' ? 'in a row' : 'total'
                              } disqualifies the player.`
                            : parsedLimit === 1
                              ? showCadencePanel
                                ? 'Missing 1 daily quota disqualifies the player (0 misses allowed).'
                                : '1 closed day with zero contribution disqualifies the player.'
                              : showCadencePanel
                                ? `Missing ${parsedLimit} daily quotas ${
                                    missCountMode === 'CONSECUTIVE' ? 'in a row' : 'total'
                                  } disqualifies the player (up to ${allowedBefore} allowed).`
                                : `${parsedLimit} closed days ${
                                    missCountMode === 'CONSECUTIVE' ? 'in a row' : 'total'
                                  } with zero contribution disqualifies the player (up to ${allowedBefore} allowed).`}
                        </p>
                      </div>
                    )}
                  </div>
                );
              })()}

              {/* Multi-Metric Scoring Weights */}
              {winCondition === 'MULTI_METRIC_POINTS' && (
                <div className="p-3.5 rounded-md bg-subtle border border-hairline space-y-2.5">
                  <div className="flex items-center justify-between">
                    <span className="text-xs font-medium text-ink">Point weights</span>
                    <button
                      type="button"
                      className="gg-btn-ghost gg-btn-sm"
                      onClick={() =>
                        setMetricWeights((prev) => [
                          ...prev,
                          { metricType: 'ACTIVE_MINUTES', pointsPerUnit: 1 },
                        ])
                      }
                    >
                      <Plus size={13} /> Add metric
                    </button>
                  </div>
                  <div className="space-y-2">
                    {metricWeights.map((w, idx) => (
                      <div key={idx} className="grid grid-cols-[1fr_90px_auto] gap-2 items-center">
                        <select
                          className="gg-input text-xs py-1.5"
                          value={w.metricType}
                          onChange={(e) =>
                            setMetricWeights((prev) =>
                              prev.map((item, i) =>
                                i === idx ? { ...item, metricType: e.target.value } : item,
                              ),
                            )
                          }
                        >
                          {METRIC_OPTIONS.filter((m) => m !== 'CUSTOM_POINTS').map((m) => (
                            <option key={m} value={m}>{formatMetricLabel(m)}</option>
                          ))}
                        </select>
                        <input
                          type="number"
                          step="any"
                          min={0.0001}
                          className="gg-input tabular-mono text-xs py-1.5"
                          value={w.pointsPerUnit}
                          onChange={(e) =>
                            setMetricWeights((prev) =>
                              prev.map((item, i) =>
                                i === idx
                                  ? { ...item, pointsPerUnit: Number(e.target.value) || 0 }
                                  : item,
                              ),
                            )
                          }
                          aria-label="Points per unit"
                        />
                        <button
                          type="button"
                          className="gg-btn-ghost gg-btn-sm p-1.5"
                          onClick={() =>
                            setMetricWeights((prev) => prev.filter((_, i) => i !== idx))
                          }
                          aria-label="Remove weight"
                        >
                          <Trash2 size={13} />
                        </button>
                      </div>
                    ))}
                  </div>
                </div>
              )}

              {/* Modifiers */}
              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="gg-label" htmlFor="cb-cap">Daily cap (optional)</label>
                  <input
                    id="cb-cap"
                    type="number"
                    placeholder="Uncapped"
                    className="gg-input tabular-mono"
                    value={dailyCap}
                    onChange={(e) => setDailyCap(e.target.value)}
                  />
                </div>
                <div>
                  <label className="gg-label" htmlFor="cb-wknd">Weekend bonus (×)</label>
                  <input
                    id="cb-wknd"
                    type="number"
                    step="0.1"
                    placeholder="1.0"
                    className="gg-input tabular-mono"
                    value={weekendMultiplier}
                    onChange={(e) => setWeekendMultiplier(e.target.value)}
                  />
                </div>
              </div>

              <label className="flex items-center gap-2 text-xs text-ink-secondary cursor-pointer">
                <input
                  type="checkbox"
                  checked={saveAsTemplate}
                  onChange={(e) => setSaveAsTemplate(e.target.checked)}
                  className="accent-teal"
                />
                <span>Save configuration to template library</span>
              </label>
            </div>

            {/* Right column: Live Schedule & XP Preview */}
            <aside className="space-y-4 lg:sticky lg:top-0">
              <div className="p-4 rounded-md bg-subtle border border-hairline space-y-3">
                <div className="text-xs font-medium uppercase tracking-[0.06em] text-ink-muted">
                  Live schedule preview
                </div>
                {preview?.schedulePreview ? (
                  <>
                    <div className="text-xs text-ink leading-relaxed">
                      {preview.schedulePreview.summaryText}
                    </div>
                    {preview.schedulePreview.checkpoints.length > 0 && (
                      <div className="divide-y divide-hairline border-y border-hairline text-xs">
                        {preview.schedulePreview.checkpoints.map((cp) => (
                          <div
                            key={cp.periodNumber}
                            className="py-1.5 flex items-center justify-between gap-2"
                          >
                            <span className="text-ink-secondary">{cp.label}</span>
                            <span className="tabular-mono font-medium text-ink">
                              {formatMetricValue(cp.target, metricType, unitLabel || null)}
                            </span>
                          </div>
                        ))}
                      </div>
                    )}
                    {preview.schedulePreview.totalPeriods > 0 && (
                      <div className="flex items-center justify-between text-xs pt-0.5">
                        <span className="text-ink-secondary">Cumulative total</span>
                        <span className="tabular-mono font-semibold text-teal">
                          {formatMetricValue(
                            preview.schedulePreview.cumulativeTarget,
                            metricType,
                            unitLabel || null,
                          )}
                        </span>
                      </div>
                    )}
                  </>
                ) : (
                  <div className="text-xs text-ink-muted">Adjust rules to calculate schedule…</div>
                )}
              </div>

              <div className="p-4 rounded-md bg-subtle border border-hairline space-y-2">
                <div className="flex items-center justify-between gap-2 text-xs">
                  <span className="text-ink-secondary font-medium">XP pool (4 players)</span>
                  <span className="gg-xp-chip">{preview?.poolXp ?? 0} XP</span>
                </div>
                {preview?.ineligibleReason ? (
                  <div className="text-xs text-error">{preview.ineligibleReason}</div>
                ) : preview ? (
                  <div className="text-xs tabular-mono text-ink-muted space-y-0.5">
                    <div>1st: {preview.payoutPreview.firstPlaceXp} XP (75%)</div>
                    <div>2nd: {preview.payoutPreview.secondPlaceXp} XP (25%)</div>
                    <div>Effort {preview.effortScore}× · Duration {preview.durationFactor}×</div>
                  </div>
                ) : null}
              </div>
            </aside>
          </div>

          {error && <div className="gg-error-banner" role="alert">{error}</div>}

          <div className="flex items-center justify-end gap-2 pt-3 border-t border-hairline">
            <button type="button" className="gg-btn-ghost" onClick={onClose}>
              Cancel
            </button>
            <button type="submit" className="gg-btn-primary" disabled={submitting}>
              {submitting ? 'Starting…' : 'Start challenge'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
