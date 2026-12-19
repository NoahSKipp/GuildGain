import React, { useState } from 'react';
import type { DailyHealthSummary, HealthCadenceMetric } from '../lib/insights';
import { getBucketValue } from '../lib/insights';
import { formatMetricValue, formatRelativeTime } from '../lib/format';

interface DailyHealthPanelProps {
  summary: DailyHealthSummary;
}

const STEPS_GOAL = 10_000;
const ACTIVE_MIN_GOAL = 45;

const METRIC_OPTIONS: Array<{ key: HealthCadenceMetric; label: string; unitLabel: string }> = [
  { key: 'STEPS', label: 'Steps', unitLabel: 'steps' },
  { key: 'DISTANCE_KM', label: 'Distance', unitLabel: 'km' },
  { key: 'ACTIVE_MINUTES', label: 'Active min', unitLabel: 'min' },
  { key: 'VOLUME_KG', label: 'Volume', unitLabel: 'kg' },
];

export const DailyHealthPanel: React.FC<DailyHealthPanelProps> = ({ summary }) => {
  const [selectedMetric, setSelectedMetric] = useState<HealthCadenceMetric>('STEPS');

  const stepsPct = Math.min(100, Math.round((summary.stepsToday / STEPS_GOAL) * 100));
  const activePct = Math.min(100, Math.round((summary.activeMinutesToday / ACTIVE_MIN_GOAL) * 100));

  const series = summary.daysLast7.map((d) => ({
    ...d,
    value: getBucketValue(d, selectedMetric),
  }));
  const maxVal = Math.max(...series.map((s) => s.value), 1);
  const total7d = series.reduce((acc, s) => acc + s.value, 0);
  const avg7d = total7d / 7;
  const activeMeta = METRIC_OPTIONS.find((m) => m.key === selectedMetric)!;

  return (
    <section className="gg-panel overflow-hidden" aria-label="Google Health daily insights">
      {/* Header + Sync Freshness */}
      <div className="px-5 py-3.5 flex flex-wrap items-center justify-between gap-2">
        <div className="flex flex-wrap items-center gap-x-2.5 gap-y-1">
          <h3 className="text-xs font-medium uppercase tracking-[0.06em] text-ink-muted">
            Google Health · Today
          </h3>
          <span className="text-xs tabular-mono text-ink-secondary">
            {summary.lastHealthSyncIso
              ? `Synced ${formatRelativeTime(summary.lastHealthSyncIso)}`
              : 'Manual logs only'}
          </span>
        </div>
        <span className="text-xs tabular-mono text-ink-muted">
          {summary.activeDaysLast7}/7 active days
        </span>
      </div>

      {/* Unified 4-Column Hairline Vitals Strip */}
      <div className="grid grid-cols-2 sm:grid-cols-4 border-y border-hairline divide-y sm:divide-y-0 sm:divide-x divide-hairline">
        {/* Steps */}
        <div className="p-4 space-y-2 border-r sm:border-r-0 border-hairline">
          <div className="text-xs text-ink-secondary">Steps</div>
          <div className="text-xl font-semibold tabular-mono tracking-tight text-ink">
            {summary.stepsToday.toLocaleString('en-US')}
          </div>
          <div className="h-[3px] w-full rounded-full bg-subtle overflow-hidden">
            <div
              className="h-full rounded-full bg-teal transition-[width] duration-200 ease-out"
              style={{ width: `${summary.stepsToday > 0 ? Math.max(3, stepsPct) : 0}%` }}
            />
          </div>
          <div className="text-xs tabular-mono text-ink-muted">
            {summary.stepsDeltaPct !== null
              ? `${summary.stepsDeltaPct >= 0 ? '+' : ''}${summary.stepsDeltaPct}% vs 7d avg`
              : `${stepsPct}% of 10k goal`}
          </div>
        </div>

        {/* Distance */}
        <div className="p-4 space-y-2">
          <div className="text-xs text-ink-secondary">Distance</div>
          <div className="text-xl font-semibold tabular-mono tracking-tight text-ink">
            {summary.distanceKmToday.toFixed(1)} <span className="text-xs font-normal text-ink-muted">km</span>
          </div>
          <div className="h-[3px] w-full" aria-hidden="true" />
          <div className="text-xs tabular-mono text-ink-muted">
            {summary.distanceKm7dTotal.toFixed(1)} km (7d)
          </div>
        </div>

        {/* Active Time */}
        <div className="p-4 space-y-2 border-r sm:border-r-0 border-hairline">
          <div className="text-xs text-ink-secondary">Active time</div>
          <div className="text-xl font-semibold tabular-mono tracking-tight text-ink">
            {summary.activeMinutesToday} <span className="text-xs font-normal text-ink-muted">min</span>
          </div>
          <div className="h-[3px] w-full rounded-full bg-subtle overflow-hidden">
            <div
              className="h-full rounded-full bg-teal transition-[width] duration-200 ease-out"
              style={{ width: `${summary.activeMinutesToday > 0 ? Math.max(3, activePct) : 0}%` }}
            />
          </div>
          <div className="text-xs tabular-mono text-ink-muted">
            Avg {summary.activeMinutes7dAvg}m/d
          </div>
        </div>

        {/* Strength Volume */}
        <div className="p-4 space-y-2">
          <div className="text-xs text-ink-secondary">Strength</div>
          <div className="text-xl font-semibold tabular-mono tracking-tight text-ink">
            {summary.volumeKgToday.toLocaleString('en-US')} <span className="text-xs font-normal text-ink-muted">kg</span>
          </div>
          <div className="h-[3px] w-full" aria-hidden="true" />
          <div className="text-xs tabular-mono text-ink-muted">
            {summary.volumeKg7dTotal.toLocaleString('en-US')} kg (7d)
          </div>
        </div>
      </div>

      {/* Real 7-Day Cadence Bar Strip */}
      <div className="px-5 py-4 space-y-3.5">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-1 overflow-x-auto" role="tablist" aria-label="7-day cadence metric">
            {METRIC_OPTIONS.map((opt) => {
              const active = selectedMetric === opt.key;
              return (
                <button
                  key={opt.key}
                  type="button"
                  role="tab"
                  aria-selected={active}
                  onClick={() => setSelectedMetric(opt.key)}
                  className={`px-2.5 py-1 text-xs font-medium rounded-sm transition-colors duration-150 ease-out whitespace-nowrap ${
                    active
                      ? 'bg-teal-soft text-teal'
                      : 'text-ink-secondary hover:bg-subtle hover:text-ink'
                  }`}
                >
                  {opt.label}
                </button>
              );
            })}
          </div>
          <span className="text-xs tabular-mono text-ink-muted">
            7d avg: {formatMetricValue(avg7d, activeMeta.key)}
          </span>
        </div>

        <div className="grid grid-cols-7 gap-2 items-end h-[72px] pt-2" role="img" aria-label={`Last 7 days ${activeMeta.label}`}>
          {series.map((day) => {
            const pct = day.value > 0 ? Math.max(12, Math.round((day.value / maxVal) * 100)) : 8;
            const barClass = day.isToday && day.value > 0
              ? 'bg-teal'
              : day.value > 0
                ? 'bg-border-strong'
                : 'bg-subtle';
            return (
              <div
                key={day.isoDate}
                className="flex flex-col items-center gap-1.5 h-full justify-end"
                title={`${day.isoDate}: ${formatMetricValue(day.value, selectedMetric)}`}
              >
                <div className="w-full flex items-end justify-center flex-1">
                  <div
                    className={`w-full max-w-[30px] rounded-sm transition-[height] duration-200 ease-out ${barClass}`}
                    style={{ height: `${pct}%` }}
                  />
                </div>
                <span
                  className={`text-xs tabular-mono leading-none ${
                    day.isToday ? 'text-ink font-semibold' : 'text-ink-muted'
                  }`}
                >
                  {day.dayLabel}
                </span>
              </div>
            );
          })}
        </div>
      </div>
    </section>
  );
};
