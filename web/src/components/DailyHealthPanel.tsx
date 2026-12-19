import React, { useState } from 'react';
import { Activity, Dumbbell, Footprints, Timer } from 'lucide-react';
import { DEFAULT_USER_PREFERENCES, type UserPreferences } from '../lib/api';
import type { DailyHealthSummary, HealthCadenceMetric } from '../lib/insights';
import { getBucketValue } from '../lib/insights';
import {
  formatDistanceValue,
  formatMetricValue,
  formatRelativeTime,
  formatWeightValue,
} from '../lib/format';
import { DailyVitalTile } from './ExpressiveVisuals';

interface DailyHealthPanelProps {
  summary: DailyHealthSummary;
  preferences?: UserPreferences;
}

export const DailyHealthPanel: React.FC<DailyHealthPanelProps> = ({
  summary,
  preferences = DEFAULT_USER_PREFERENCES,
}) => {
  const [selectedMetric, setSelectedMetric] = useState<HealthCadenceMetric>('STEPS');

  const stepsGoal = preferences.dailyStepsGoal;
  const activeGoal = preferences.dailyActiveMinutesGoal;
  const unitSystem = preferences.unitSystem;
  const weekStartsOn = summary.weekStartsOn ?? preferences.weekStartsOn;

  const metricOptions: Array<{ key: HealthCadenceMetric; label: string }> = [
    { key: 'STEPS', label: 'Steps' },
    { key: 'DISTANCE_KM', label: unitSystem === 'IMPERIAL' ? 'mi' : 'km' },
    { key: 'ACTIVE_MINUTES', label: 'min' },
    { key: 'VOLUME_KG', label: unitSystem === 'IMPERIAL' ? 'lb' : 'kg' },
  ];

  const stepsPct = Math.min(1, summary.stepsToday / Math.max(1, stepsGoal));
  const activePct = Math.min(1, summary.activeMinutesToday / Math.max(1, activeGoal));

  const series = (summary.weekDays.length === 7 ? summary.weekDays : summary.daysLast7).map((d) => ({
    ...d,
    value: getBucketValue(d, selectedMetric),
  }));
  const maxVal = Math.max(...series.map((s) => s.value), 1);
  const totalWeek = series.reduce((acc, s) => acc + s.value, 0);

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
                : `Goal ${stepsGoal.toLocaleString('en-US')}`
            }
            progress={stepsPct}
            tone="emerald"
            selected={selectedMetric === 'STEPS'}
            onClick={() => setSelectedMetric('STEPS')}
          />
          <DailyVitalTile
            icon={<Activity size={24} strokeWidth={2.2} />}
            label="Distance"
            value={formatDistanceValue(summary.distanceKmToday, unitSystem)}
            subtitle={`${formatDistanceValue(summary.distanceKm7dTotal, unitSystem)} · 7d`}
            tone="coral"
            selected={selectedMetric === 'DISTANCE_KM'}
            onClick={() => setSelectedMetric('DISTANCE_KM')}
          />
          <DailyVitalTile
            icon={<Timer size={24} strokeWidth={2.2} />}
            label="Active"
            value={`${summary.activeMinutesToday} min`}
            subtitle={`Goal ${activeGoal}m · avg ${summary.activeMinutes7dAvg}m`}
            progress={activePct}
            tone="cobalt"
            selected={selectedMetric === 'ACTIVE_MINUTES'}
            onClick={() => setSelectedMetric('ACTIVE_MINUTES')}
          />
          <DailyVitalTile
            icon={<Dumbbell size={24} strokeWidth={2.2} />}
            label="Strength"
            value={formatWeightValue(summary.volumeKgToday, unitSystem)}
            subtitle={`${formatWeightValue(summary.volumeKg7dTotal, unitSystem)} · 7d`}
            tone="violet"
            selected={selectedMetric === 'VOLUME_KG'}
            onClick={() => setSelectedMetric('VOLUME_KG')}
          />
        </div>
      </section>

      {/* Weekly Rhythm Bar Chart (aligned to user's weekStartsOn) */}
      <section className="gg-panel p-5 space-y-4" aria-label="Weekly rhythm">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <h3 className="text-base font-bold text-ink">Weekly rhythm</h3>
            <p className="text-xs text-ink-secondary tabular-mono">
              {summary.activeDaysThisWeek} active days ·{' '}
              {weekStartsOn === 'SUNDAY' ? 'Sun–Sat' : 'Mon–Sun'}
            </p>
          </div>
          <span
            className="text-xs font-bold tabular-mono"
            style={{ color: 'var(--accent-cobalt-bright)' }}
          >
            {formatMetricValue(totalWeek, selectedMetric, null, unitSystem)}
          </span>
        </div>

        <div
          className="flex items-center gap-1.5 overflow-x-auto"
          role="tablist"
          aria-label="Weekly cadence metric"
        >
          {metricOptions.map((opt) => {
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
          aria-label={`This week ${selectedMetric}`}
        >
          {series.map((day) => {
            const pct =
              !day.isFuture && day.value > 0
                ? Math.max(14, Math.round((day.value / maxVal) * 100))
                : 8;
            return (
              <div
                key={day.isoDate}
                className="flex flex-col items-center gap-2 h-full justify-end"
                title={
                  day.isFuture
                    ? `${day.isoDate}: Upcoming`
                    : `${day.isoDate}: ${formatMetricValue(day.value, selectedMetric, null, unitSystem)}`
                }
              >
                <div className="w-full flex items-end justify-center flex-1">
                  <div
                    className={`w-full max-w-[34px] rounded-t-[8px] rounded-b-[4px] transition-[height] duration-200 ease-out ${
                      day.isFuture ? 'border border-dashed border-hairline/70' : ''
                    }`}
                    style={{
                      height: `${pct}%`,
                      backgroundColor: day.isFuture
                        ? 'transparent'
                        : day.isToday && day.value > 0
                          ? 'var(--accent-cobalt-bright)'
                          : day.value > 0
                            ? 'color-mix(in srgb, var(--accent-cobalt-bright) 54%, transparent)'
                            : 'var(--bg-subtle)',
                    }}
                  />
                </div>
                <span
                  className={`text-xs tabular-mono leading-none ${
                    day.isToday
                      ? 'text-ink font-bold'
                      : day.isFuture
                        ? 'text-ink-muted/50'
                        : 'text-ink-muted'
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
