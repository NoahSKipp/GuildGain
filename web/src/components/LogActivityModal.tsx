import React, { useState } from 'react';
import { X } from 'lucide-react';
import { formatMetricValue } from '../lib/format';

interface LogActivityModalProps {
  competitionId?: string | null;
  defaultTab?: 'strength' | 'general';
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
  onClose,
  onSubmit,
}) => {
  const [tab, setTab] = useState<'strength' | 'general'>(defaultTab);
  const [exerciseName, setExerciseName] = useState('Barbell Squat');
  const [sets, setSets] = useState('4');
  const [reps, setReps] = useState('8');
  const [weightKg, setWeightKg] = useState('80');

  const [metricType, setMetricType] = useState('STEPS');
  const [value, setValue] = useState('5000');

  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const totalVolume =
    (Number(sets) || 0) >= 1 && (Number(reps) || 0) >= 1 && (Number(weightKg) || 0) >= 0
      ? Number(((Number(sets) || 0) * (Number(reps) || 0) * (Number(weightKg) || 0)).toFixed(2))
      : 0;

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      if (tab === 'strength') {
        await onSubmit({
          competitionId,
          metricType: 'VOLUME_KG',
          exerciseName: exerciseName.trim() || 'Gym Lift',
          sets: Number(sets),
          reps: Number(reps),
          weightKg: Number(weightKg),
        });
      } else {
        await onSubmit({
          competitionId,
          metricType,
          value: Number(value),
        });
      }
      onClose();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to log activity');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal-card" onClick={(e) => e.stopPropagation()}>
        <div className="row-between" style={{ marginBottom: 14 }}>
          <h2 style={{ margin: 0, fontSize: 20 }}>Log Activity</h2>
          <button className="btn btn-ghost btn-sm" onClick={onClose} aria-label="Close">
            <X size={16} />
          </button>
        </div>

        <div className="tabs">
          <button
            type="button"
            className={`tab-btn ${tab === 'strength' ? 'active' : ''}`}
            onClick={() => setTab('strength')}
          >
            Strength Lift
          </button>
          <button
            type="button"
            className={`tab-btn ${tab === 'general' ? 'active' : ''}`}
            onClick={() => setTab('general')}
          >
            General Metric
          </button>
        </div>

        <form className="stack" onSubmit={handleSubmit}>
          {tab === 'strength' ? (
            <>
              <div className="field">
                <label>Exercise Name</label>
                <input
                  className="input"
                  value={exerciseName}
                  onChange={(e) => setExerciseName(e.target.value)}
                  required
                />
              </div>
              <div className="grid-3">
                <div className="field">
                  <label>Sets</label>
                  <input
                    className="input"
                    type="number"
                    min={1}
                    max={100}
                    value={sets}
                    onChange={(e) => setSets(e.target.value)}
                    required
                  />
                </div>
                <div className="field">
                  <label>Reps</label>
                  <input
                    className="input"
                    type="number"
                    min={1}
                    max={500}
                    value={reps}
                    onChange={(e) => setReps(e.target.value)}
                    required
                  />
                </div>
                <div className="field">
                  <label>Weight (kg)</label>
                  <input
                    className="input"
                    type="number"
                    min={0}
                    step="0.5"
                    value={weightKg}
                    onChange={(e) => setWeightKg(e.target.value)}
                    required
                  />
                </div>
              </div>
              <div
                className="tonal-tile"
                style={{
                  background: 'var(--sage-soft)',
                  flexDirection: 'row',
                  alignItems: 'center',
                  padding: '14px 18px',
                }}
              >
                <span className="small" style={{ fontWeight: 600 }}>
                  Calculated volume
                </span>
                <span className="tnum" style={{ color: 'var(--sage)', fontWeight: 700, fontSize: 16 }}>
                  {formatMetricValue(totalVolume, 'VOLUME_KG')}
                </span>
              </div>
            </>
          ) : (
            <>
              <div className="field">
                <label>Metric Type</label>
                <select className="select" value={metricType} onChange={(e) => setMetricType(e.target.value)}>
                  <option value="STEPS">Steps</option>
                  <option value="DISTANCE_KM">Distance (km)</option>
                  <option value="ACTIVE_MINUTES">Active Minutes</option>
                  <option value="CALORIES_KCAL">Calories (kcal)</option>
                  <option value="WORKOUT_COUNT">Workouts</option>
                  <option value="VOLUME_KG">Strength Volume (kg)</option>
                </select>
              </div>
              <div className="field">
                <label>Value</label>
                <input
                  className="input"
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

          {error && <div className="error-banner">{error}</div>}

          <div className="row" style={{ justifyContent: 'flex-end', marginTop: 6 }}>
            <button type="button" className="btn btn-ghost" onClick={onClose}>
              Cancel
            </button>
            <button
              type="submit"
              className="btn btn-primary"
              disabled={submitting || (tab === 'strength' ? totalVolume <= 0 : Number(value) <= 0)}
            >
              {submitting ? 'Saving...' : 'Save Activity'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
