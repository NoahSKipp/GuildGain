import React, { useState } from 'react';
import { Activity, Dumbbell, Timer } from 'lucide-react';
import type { DailyHealthSummary, HealthCadenceMetric } from '../lib/insights';
import { getBucketValue } from '../lib/insights';
import { formatMetricValue, formatRelativeTime } from '../lib/format';
import { SculpturalGoalDial, TonalMetricCapsule } from './ExpressiveVisuals';

interface DailyHealthPanelProps {
  summary: DailyHealthSummary;
}

const STEPS_GOAL = 10_000;

const METRIC_OPTIONS: Array<{ key: HealthCadenceMetric; label: string }> = [
  { key: 'STEPS', label: 'Steps' },
  { key: 'DISTANCE_KM', label: 'km' },
  { key: 'ACTIVE_MINUTES', label: 'min' },
  { key: 'VOLUME_KG', label: 'kg' },
];

export const DailyHealthCockpit: React.FC<DailyHealthPanelProps> = ({ summary }) => {
  const stepsPct = Math.min(1, summary.stepsToday / STEPS_GOAL);

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <span className="text-xs font-medium text-ink-secondary tabular-mono">
          {summary.lastHealthSyncIso
            ? `Synced ${formatRelativeTime(summary.lastHealthSyncIso)}`
            : 'Manual logs only'}
        </span>
        <span className="px-2.5 py-0.5 rounded-full bg-surface/60 text-xs font-semibold tabular-mono text-ink-secondary">
          {summary.activeDaysLast7}/7 active days
        </span>
      </div>

      <div className="flex flex-col sm:flex-row items-center gap-5">
        <SculpturalGoalDial
          progress={stepsPct}
          valueText={summary.stepsToday.toLocaleString('en-US')}
          labelText="Steps"
          sublabelText={
            summary.stepsDeltaPct !== null
              ? `${summary.stepsDeltaPct >= 0 ? '+' : ''}${summary.stepsDeltaPct}% vs 7d avg`
              : 'of 10,000'
          }
          size={176}
          strokeWidth={20}
          accentColor="var(--accent-teal-arc)"
        />

        <div className="grid grid-cols-1 gap-2.5 flex-1 w-full">
          <TonalMetricCapsule
            icon={<Activity size={24} strokeWidth={2.2} />}
            label="Distance"
            value={`${summary.distanceKmToday.toFixed(1)} km`}
            subtext={`${summary.distanceKm7dTotal.toFixed(1)} km (7d)`}
            tone="emerald"
          />
          <TonalMetricCapsule
            icon={<Timer size={24} strokeWidth={2.2} />}
            label="Active time"
            value={`${summary.activeMinutesToday} min`}
            subtext={`Avg ${summary.activeMinutes7dAvg}m/d`}
            tone="cobalt"
          />
          <TonalMetricCapsule
            icon={<Dumbbell size={24} strokeWidth={2.2} />}
            label="Strength"
            value={`${summary.volumeKgToday.toLocaleString('en-US')} kg`}
            subtext={`${summary.volumeKg7dTotal.toLocaleString('en-US')} kg (7d)`}
            tone="violet"
          />
        </div>
      </div>
    </div>
  );
};

export const DailyHealthPanel: React.FC<DailyHealthPanelProps> = ({ summary }) => {
  const [selectedMetric, setSelectedMetric] = useState<HealthCadenceMetric>('STEPS');

  const series = summary.daysLast7.map((d) => ({
    ...d,
    value: getBucketValue(d, selectedMetric),
  }));
  const maxVal = Math.max(...series.map((s) => s.value), 1);
  const total7d = series.reduce((acc, s) => acc + s.value, 0);

  return (
    <section className="gg-panel p-5 space-y-4" aria-label="Weekly activity cadence">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h3 className="text-base font-bold text-ink">This week</h3>
          <p className="text-xs text-ink-secondary tabular-mono">
            {summary.activeDaysLast7} of 7 active days
          </p>
        </div>
        <span className="text-xs font-bold tabular-mono" style={{ color: 'var(--accent-cobalt-bright)' }}>
          {formatMetricValue(total7d, selectedMetric)}
        </span>
      </div>

      {/* Pill metric toggles */}
      <div className="flex items-center gap-1.5 overflow-x-auto" role="tablist" aria-label="7-day cadence metric">
        {METRIC_OPTIONS.map((opt) => {
          const active = selectedMetric === opt.key;
          return (
            <button
              key={opt.key}
              type="button"
              role="tab"
              aria-selected={active}
              onClick={() => setSelectedMetric(opt.key)}
              className={`px-3 py-1.5 text-xs font-semibold rounded-full transition-colors duration-150 whitespace-nowrap ${
                active ? 'text-white' : 'bg-subtle text-ink-secondary hover:text-ink'
              }`}
              style={active ? { backgroundColor: 'var(--accent-cobalt-bright)' } : undefined}
            >
              {opt.label}
            </button>
          );
        })}
      </div>

      {/* Tall rounded Hevy-inspired bars */}
      <div
        className="grid grid-cols-7 gap-2.5 items-end h-[112px] pt-2"
        role="img"
        aria-label={`Last 7 days ${selectedMetric}`}
      >
        {series.map((day) => {
          const pct = day.value > 0 ? Math.max(14, Math.round((day.value / maxVal) * 100)) : 8;
          return (
            <div
              key={day.isoDate}
              className="flex flex-col items-center gap-2 h-full justify-end"
              title={`${day.isoDate}: ${formatMetricValue(day.value, selectedMetric)}`}
            >
              <div className="w-full flex items-end justify-center flex-1">
                <div
                  className="w-full max-w-[34px] rounded-t-[8px] rounded-b-[4px] transition-[height] duration-200 ease-out"
                  style={{
                    height: `${pct}%`,
                    backgroundColor:
                      day.isToday && day.value > 0
                        ? 'var(--accent-cobalt-bright)'
                        : day.value > 0
                          ? 'color-mix(in srgb, var(--accent-cobalt-bright) 58%, transparent)'
                          : 'var(--bg-subtle)',
                  }}
                />
              </div>
              <span
                className={`text-xs tabular-mono leading-none ${
                  day.isToday ? 'text-ink font-bold' : 'text-ink-muted'
                }`}
              >
                {day.dayLabel}
              </span>
            </div>
          );
        })}
      </div>
    </section>
  );
};
