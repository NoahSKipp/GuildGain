import React, { useState } from 'react';
import { X } from 'lucide-react';
import type { UnitSystem } from '../lib/api';
import { formatMetricValue } from '../lib/format';

const KG_TO_LB = 2.20462;

export type LogModalTab = 'strength' | 'reps' | 'duration' | 'general';

interface LogActivityModalProps {
  competitionId?: string | null;
  defaultTab?: LogModalTab;
  defaultMetricType?: string;
  defaultExerciseName?: string;
  defaultValue?: number;
  unitSystem?: UnitSystem;
  onClose: () => void;
  onSubmit: (payload: {
    competitionId?: string | null;
    metricType: string;
    value?: number;
    exerciseName?: string;
    sets?: number;
    reps?: number;
    weightKg?: number;
  }) => Promise<void>;
}

export const LogActivityModal: React.FC<LogActivityModalProps> = ({
  competitionId = null,
  defaultTab = 'strength',
  defaultMetricType = 'STEPS',
  defaultExerciseName,
  defaultValue,
  unitSystem = 'METRIC',
  onClose,
  onSubmit,
}) => {
  const isImperial = unitSystem === 'IMPERIAL';
  const [tab, setTab] = useState<LogModalTab>(defaultTab);
  const [exerciseName, setExerciseName] = useState(
    defaultExerciseName || (defaultTab === 'reps' ? 'Pushups' : defaultTab === 'duration' ? 'Plank' : 'Barbell Squat'),
  );
  const [sets, setSets] = useState(defaultTab === 'reps' ? '1' : '4');
  const [reps, setReps] = useState(
    defaultTab === 'reps' && defaultValue ? String(Math.ceil(defaultValue)) : '8',
  );
  const [weightInput, setWeightInput] = useState(isImperial ? '175' : '80');
  const [durationSec, setDurationSec] = useState(
    defaultTab === 'duration' && defaultValue ? String(Math.ceil(defaultValue)) : '60',
  );

  const [metricType, setMetricType] = useState(defaultMetricType);
  const [value, setValue] = useState(
    defaultValue && defaultTab === 'general' ? String(defaultValue) : '5000',
  );

  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const parsedSets = Number(sets) || 0;
  const parsedReps = Number(reps) || 0;
  const parsedWeightInput = Number(weightInput) || 0;
  const parsedWeightKg = isImperial ? parsedWeightInput / KG_TO_LB : parsedWeightInput;
  const parsedDuration = Number(durationSec) || 0;
  const totalVolumeKg =
    parsedSets >= 1 && parsedReps >= 1 && parsedWeightKg >= 0
      ? Number((parsedSets * parsedReps * parsedWeightKg).toFixed(2))
      : 0;
  const totalReps = parsedSets >= 1 && parsedReps >= 1 ? parsedSets * parsedReps : 0;
  const parsedValue = Number(value) || 0;

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setError(null);
    if (tab === 'strength' && (!exerciseName.trim() || totalVolumeKg <= 0)) {
      setError('Enter an exercise name and valid sets, reps, and weight.');
      return;
    }
    if (tab === 'reps' && (!exerciseName.trim() || totalReps <= 0)) {
      setError('Enter an exercise name and valid sets × reps.');
      return;
    }
    if (tab === 'duration' && (!exerciseName.trim() || parsedDuration <= 0)) {
      setError('Enter an exercise name and positive duration in seconds.');
      return;
    }
    if (tab === 'general' && parsedValue <= 0) {
      setError('Enter a value greater than zero.');
      return;
    }

    setSubmitting(true);
    try {
      if (tab === 'strength') {
        await onSubmit({
          competitionId,
          metricType: 'VOLUME_KG',
          exerciseName: exerciseName.trim(),
          sets: parsedSets,
          reps: parsedReps,
          weightKg: Number(parsedWeightKg.toFixed(2)),
        });
      } else if (tab === 'reps') {
        await onSubmit({
          competitionId,
          metricType: 'REPS',
          exerciseName: exerciseName.trim(),
          sets: parsedSets,
          reps: parsedReps,
          value: totalReps,
        });
      } else if (tab === 'duration') {
        await onSubmit({
          competitionId,
          metricType: 'DURATION_SECONDS',
          exerciseName: exerciseName.trim(),
          value: parsedDuration,
        });
      } else {
        await onSubmit({
          competitionId,
          metricType,
          value: parsedValue,
        });
      }
      onClose();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to log activity.');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div
      className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4"
      onClick={onClose}
      role="dialog"
      aria-modal="true"
      aria-labelledby="log-activity-title"
    >
      <div
        className="gg-panel w-full max-w-md p-6 space-y-5"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-center justify-between gap-4">
          <h2 id="log-activity-title" className="text-lg font-semibold tracking-tight text-ink">
            Log workout
          </h2>
          <button
            type="button"
            className="gg-btn-ghost gg-btn-sm p-1.5"
            onClick={onClose}
            aria-label="Close dialog"
          >
            <X size={16} />
          </button>
        </div>

        <div className="grid grid-cols-4 p-1 rounded-md bg-subtle border border-hairline gap-1" role="tablist">
          {([
            ['strength', 'Volume'],
            ['reps', 'Reps'],
            ['duration', 'Hold'],
            ['general', 'Metric'],
          ] as const).map(([key, label]) => (
            <button
              key={key}
              type="button"
              role="tab"
              aria-selected={tab === key}
              className={`py-1.5 text-xs font-medium rounded-sm transition-colors duration-150 ease-out ${
                tab === key
                  ? 'bg-surface text-ink border border-hairline'
                  : 'text-ink-secondary hover:text-ink'
              }`}
              onClick={() => {
                setError(null);
                setTab(key);
              }}
            >
              {label}
            </button>
          ))}
        </div>

        <form className="space-y-4" onSubmit={handleSubmit} noValidate>
          {tab === 'strength' && (
            <>
              <div>
                <label className="gg-label" htmlFor="log-exercise">Exercise</label>
                <input
                  id="log-exercise"
                  className="gg-input"
                  value={exerciseName}
                  onChange={(e) => setExerciseName(e.target.value)}
                  required
                />
              </div>
              <div className="grid grid-cols-3 gap-3">
                <div>
                  <label className="gg-label" htmlFor="log-sets">Sets</label>
                  <input
                    id="log-sets"
                    className="gg-input tabular-mono"
                    type="number"
                    min={1}
                    max={100}
                    value={sets}
                    onChange={(e) => setSets(e.target.value)}
                    required
                  />
                </div>
                <div>
                  <label className="gg-label" htmlFor="log-reps">Reps</label>
                  <input
                    id="log-reps"
                    className="gg-input tabular-mono"
                    type="number"
                    min={1}
                    max={500}
                    value={reps}
                    onChange={(e) => setReps(e.target.value)}
                    required
                  />
                </div>
                <div>
                  <label className="gg-label" htmlFor="log-weight">
                    Weight ({isImperial ? 'lb' : 'kg'})
                  </label>
                  <input
                    id="log-weight"
                    className="gg-input tabular-mono"
                    type="number"
                    min={0}
                    step="0.5"
                    value={weightInput}
                    onChange={(e) => setWeightInput(e.target.value)}
                    required
                  />
                </div>
              </div>
              <div className="flex items-center justify-between px-3.5 py-3 rounded-md bg-subtle border border-hairline">
                <span className="text-xs text-ink-secondary">Calculated volume</span>
                <span className="text-sm font-semibold text-teal tabular-mono">
                  {formatMetricValue(totalVolumeKg, 'VOLUME_KG', null, unitSystem)}
                </span>
              </div>
            </>
          )}

          {tab === 'reps' && (
            <>
              <div>
                <label className="gg-label" htmlFor="log-rep-ex">Exercise</label>
                <input
                  id="log-rep-ex"
                  className="gg-input"
                  value={exerciseName}
                  onChange={(e) => setExerciseName(e.target.value)}
                  placeholder="Pushups, Burpees, Pull-ups"
                  required
                />
              </div>
              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="gg-label" htmlFor="log-rep-sets">Sets</label>
                  <input
                    id="log-rep-sets"
                    className="gg-input tabular-mono"
                    type="number"
                    min={1}
                    max={100}
                    value={sets}
                    onChange={(e) => setSets(e.target.value)}
                    required
                  />
                </div>
                <div>
                  <label className="gg-label" htmlFor="log-rep-count">Reps per set</label>
                  <input
                    id="log-rep-count"
                    className="gg-input tabular-mono"
                    type="number"
                    min={1}
                    max={1000}
                    value={reps}
                    onChange={(e) => setReps(e.target.value)}
                    required
                  />
                </div>
              </div>
              <div className="flex items-center justify-between px-3.5 py-3 rounded-md bg-subtle border border-hairline">
                <span className="text-xs text-ink-secondary">Total reps</span>
                <span className="text-sm font-semibold text-teal tabular-mono">
                  {totalReps.toLocaleString('en-US')} reps
                </span>
              </div>
            </>
          )}

          {tab === 'duration' && (
            <>
              <div>
                <label className="gg-label" htmlFor="log-hold-ex">Exercise</label>
                <input
                  id="log-hold-ex"
                  className="gg-input"
                  value={exerciseName}
                  onChange={(e) => setExerciseName(e.target.value)}
                  placeholder="Plank, Dead Hang, Cold Plunge"
                  required
                />
              </div>
              <div>
                <label className="gg-label" htmlFor="log-hold-sec">Duration (seconds)</label>
                <input
                  id="log-hold-sec"
                  className="gg-input tabular-mono"
                  type="number"
                  min={1}
                  step="any"
                  value={durationSec}
                  onChange={(e) => setDurationSec(e.target.value)}
                  required
                />
              </div>
            </>
          )}

          {tab === 'general' && (
            <>
              <div>
                <label className="gg-label" htmlFor="log-metric-type">Metric type</label>
                <select
                  id="log-metric-type"
                  className="gg-input"
                  value={metricType}
                  onChange={(e) => setMetricType(e.target.value)}
                >
                  <option value="STEPS">Steps</option>
                  <option value="DISTANCE_KM">Distance (km)</option>
                  <option value="ACTIVE_MINUTES">Active minutes</option>
                  <option value="CALORIES_KCAL">Calories (kcal)</option>
                  <option value="WORKOUT_COUNT">Workouts</option>
                  <option value="VOLUME_KG">Strength volume (kg)</option>
                  <option value="REPS">Reps</option>
                  <option value="DURATION_SECONDS">Duration (seconds)</option>
                </select>
              </div>
              <div>
                <label className="gg-label" htmlFor="log-metric-value">Value</label>
                <input
                  id="log-metric-value"
                  className="gg-input tabular-mono"
                  type="number"
                  min={0.1}
                  step="any"
                  value={value}
                  onChange={(e) => setValue(e.target.value)}
                  required
                />
              </div>
            </>
          )}

          {error && <div className="gg-error-banner" role="alert">{error}</div>}

          <div className="flex items-center justify-end gap-2 pt-2">
            <button type="button" className="gg-btn-ghost" onClick={onClose}>
              Cancel
            </button>
            <button type="submit" className="gg-btn-primary" disabled={submitting}>
              {submitting ? 'Saving…' : 'Save workout'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
