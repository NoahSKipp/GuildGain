import React, { useState } from 'react';
import { Activity, Dumbbell, Footprints, Timer } from 'lucide-react';
import type { DailyHealthSummary, HealthCadenceMetric } from '../lib/insights';
import { getBucketValue } from '../lib/insights';
import { formatMetricValue, formatRelativeTime } from '../lib/format';
import { DailyVitalTile } from './ExpressiveVisuals';

interface DailyHealthPanelProps {
  summary: DailyHealthSummary;
}

const STEPS_GOAL = 10_000;
const ACTIVE_GOAL = 45;

const METRIC_OPTIONS: Array<{ key: HealthCadenceMetric; label: string }> = [
  { key: 'STEPS', label: 'Steps' },
  { key: 'DISTANCE_KM', label: 'km' },
  { key: 'ACTIVE_MINUTES', label: 'min' },
  { key: 'VOLUME_KG', label: 'kg' },
];

export const DailyHealthPanel: React.FC<DailyHealthPanelProps> = ({ summary }) => {
  const [selectedMetric, setSelectedMetric] = useState<HealthCadenceMetric>('STEPS');

  const stepsPct = Math.min(1, summary.stepsToday / STEPS_GOAL);
  const activePct = Math.min(1, summary.activeMinutesToday / ACTIVE_GOAL);

  const series = summary.daysLast7.map((d) => ({
    ...d,
    value: getBucketValue(d, selectedMetric),
  }));
  const maxVal = Math.max(...series.map((s) => s.value), 1);
  const total7d = series.reduce((acc, s) => acc + s.value, 0);

  return (
    <div className="space-y-4">
      {/* Daily Pulse 2x2 Tactile Icon Grid */}
      <section className="space-y-3" aria-label="Daily pulse">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h3 className="text-[11px] font-semibold uppercase tracking-[0.1em] text-ink-muted tabular-mono">
            Daily pulse
          </h3>
          <span className="px-2.5 py-0.5 rounded-full bg-surface text-xs font-medium tabular-mono text-ink-secondary">
            {summary.lastHealthSyncIso
              ? `Synced ${formatRelativeTime(summary.lastHealthSyncIso)}`
              : 'Manual logs only'}
          </span>
        </div>

        <div className="grid grid-cols-2 gap-3">
          <DailyVitalTile
            icon={<Footprints size={24} strokeWidth={2.2} />}
            label="Steps"
            value={summary.stepsToday.toLocaleString('en-US')}
            subtitle={
              summary.stepsDeltaPct !== null
                ? `${summary.stepsDeltaPct >= 0 ? '+' : ''}${summary.stepsDeltaPct}% vs 7d avg`
                : 'Goal 10,000'
            }
            progress={stepsPct}
            tone="emerald"
            selected={selectedMetric === 'STEPS'}
            onClick={() => setSelectedMetric('STEPS')}
          />
          <DailyVitalTile
            icon={<Activity size={24} strokeWidth={2.2} />}
            label="Distance"
            value={`${summary.distanceKmToday.toFixed(1)} km`}
            subtitle={`${summary.distanceKm7dTotal.toFixed(1)} km · 7d`}
            tone="coral"
            selected={selectedMetric === 'DISTANCE_KM'}
            onClick={() => setSelectedMetric('DISTANCE_KM')}
          />
          <DailyVitalTile
            icon={<Timer size={24} strokeWidth={2.2} />}
            label="Active"
            value={`${summary.activeMinutesToday} min`}
            subtitle={`Goal 45m · avg ${summary.activeMinutes7dAvg}m`}
            progress={activePct}
            tone="cobalt"
            selected={selectedMetric === 'ACTIVE_MINUTES'}
            onClick={() => setSelectedMetric('ACTIVE_MINUTES')}
          />
          <DailyVitalTile
            icon={<Dumbbell size={24} strokeWidth={2.2} />}
            label="Strength"
            value={`${summary.volumeKgToday.toLocaleString('en-US')} kg`}
            subtitle={`${summary.volumeKg7dTotal.toLocaleString('en-US')} kg · 7d`}
            tone="violet"
            selected={selectedMetric === 'VOLUME_KG'}
            onClick={() => setSelectedMetric('VOLUME_KG')}
          />
        </div>
      </section>

      {/* Weekly Rhythm Bar Chart */}
      <section className="gg-panel p-5 space-y-4" aria-label="Weekly rhythm">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <h3 className="text-base font-bold text-ink">Weekly rhythm</h3>
            <p className="text-xs text-ink-secondary tabular-mono">
              {summary.activeDaysLast7} of 7 active days
            </p>
          </div>
          <span className="text-xs font-bold tabular-mono" style={{ color: 'var(--accent-cobalt-bright)' }}>
            {formatMetricValue(total7d, selectedMetric)}
          </span>
        </div>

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
                  active ? 'text-[#0c0f13]' : 'bg-subtle text-ink-secondary hover:text-ink'
                }`}
                style={active ? { backgroundColor: 'var(--accent-cobalt-bright)' } : undefined}
              >
                {opt.label}
              </button>
            );
          })}
        </div>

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
                            ? 'color-mix(in srgb, var(--accent-cobalt-bright) 54%, transparent)'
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
    </div>
  );
};
