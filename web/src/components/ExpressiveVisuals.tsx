import React from 'react';
import { Activity, Bike, Dumbbell, Footprints, Play, Trophy, Waves } from 'lucide-react';
import type { CompetitionTemplate } from '../lib/api';
import { formatMetricValue, formatWinCondition } from '../lib/format';

export type CapsuleTone = 'emerald' | 'violet' | 'cobalt' | 'coral';

const TONE_STYLES: Record<CapsuleTone, { bg: string; ink: string }> = {
  emerald: { bg: 'var(--cap-emerald)', ink: 'var(--cap-emerald-ink)' },
  violet: { bg: 'var(--cap-violet)', ink: 'var(--cap-violet-ink)' },
  cobalt: { bg: 'var(--cap-cobalt)', ink: 'var(--cap-cobalt-ink)' },
  coral: { bg: 'var(--cap-coral)', ink: 'var(--cap-coral-ink)' },
};

export function sportTone(sportCategory: string): CapsuleTone {
  switch (sportCategory.toUpperCase()) {
    case 'RUNNING':
      return 'coral';
    case 'WALKING':
      return 'emerald';
    case 'STRENGTH':
      return 'violet';
    case 'CYCLING':
    case 'SWIMMING':
      return 'cobalt';
    default:
      return 'emerald';
  }
}

export function SportIcon({ sport, className = 'w-5 h-5' }: { sport: string; className?: string }) {
  switch (sport.toUpperCase()) {
    case 'RUNNING':
      return <Activity className={className} />;
    case 'WALKING':
      return <Footprints className={className} />;
    case 'STRENGTH':
      return <Dumbbell className={className} />;
    case 'CYCLING':
      return <Bike className={className} />;
    case 'SWIMMING':
      return <Waves className={className} />;
    default:
      return <Trophy className={className} />;
  }
}

interface SculpturalGoalDialProps {
  progress: number;
  valueText: string;
  labelText: string;
  sublabelText?: string;
  size?: number;
  strokeWidth?: number;
  accentColor?: string;
}

export const SculpturalGoalDial: React.FC<SculpturalGoalDialProps> = ({
  progress,
  valueText,
  labelText,
  sublabelText,
  size = 168,
  strokeWidth = 17,
  accentColor = 'var(--accent-teal-arc)',
}) => {
  const clamped = Math.max(0, Math.min(1, progress));
  const r = (size - strokeWidth - 6) / 2;
  const cx = size / 2;
  const cy = size / 2;
  const startDeg = 135;
  const fullSweep = 270;
  const activeSweep = fullSweep * clamped;

  const toRad = (deg: number) => (deg * Math.PI) / 180;
  const pt = (deg: number) => ({
    x: cx + r * Math.cos(toRad(deg)),
    y: cy + r * Math.sin(toRad(deg)),
  });

  const arcPath = (sweep: number) => {
    const start = pt(startDeg);
    const end = pt(startDeg + sweep);
    const largeArc = sweep > 180 ? 1 : 0;
    return `M ${start.x} ${start.y} A ${r} ${r} 0 ${largeArc} 1 ${end.x} ${end.y}`;
  };

  const tip = pt(startDeg + activeSweep);

  return (
    <div
      className="relative inline-flex items-center justify-center shrink-0"
      style={{ width: size, height: size }}
    >
      <svg width={size} height={size} viewBox={`0 0 ${size} ${size}`} aria-hidden="true">
        <path
          d={arcPath(fullSweep)}
          fill="none"
          stroke="currentColor"
          strokeOpacity={0.11}
          strokeWidth={strokeWidth}
          strokeLinecap="round"
        />
        {activeSweep > 1 && (
          <path
            d={arcPath(activeSweep)}
            fill="none"
            stroke={accentColor}
            strokeWidth={strokeWidth}
            strokeLinecap="round"
          />
        )}
        <circle cx={tip.x} cy={tip.y} r={strokeWidth * 0.52} fill={accentColor} />
        <circle cx={tip.x} cy={tip.y} r={strokeWidth * 0.24} fill="var(--bg-canvas)" />
      </svg>
      <div className="absolute inset-0 flex flex-col items-center justify-center px-5 text-center pointer-events-none">
        <span className="text-2xl sm:text-3xl font-bold tabular-mono tracking-tight text-ink leading-none">
          {valueText}
        </span>
        <span
          className="text-[11px] font-semibold mt-1 leading-tight"
          style={{ color: accentColor }}
        >
          {labelText}
        </span>
        {sublabelText && (
          <span className="text-[10px] text-ink-muted tabular-mono mt-0.5 leading-tight truncate max-w-full">
            {sublabelText}
          </span>
        )}
      </div>
    </div>
  );
};

interface TonalMetricCapsuleProps {
  icon: React.ReactNode;
  label: string;
  value: string;
  subtext?: string;
  tone: CapsuleTone;
  onClick?: () => void;
}

export const TonalMetricCapsule: React.FC<TonalMetricCapsuleProps> = ({
  icon,
  label,
  value,
  subtext,
  tone,
  onClick,
}) => {
  const palette = TONE_STYLES[tone];
  const Wrapper = onClick ? 'button' : 'div';
  return (
    <Wrapper
      type={onClick ? 'button' : undefined}
      onClick={onClick}
      className={`w-full rounded-[20px] px-3.5 py-2.5 flex items-center gap-3 text-left transition-opacity duration-150 ${
        onClick ? 'hover:opacity-90 cursor-pointer' : ''
      }`}
      style={{ backgroundColor: palette.bg }}
    >
      <div
        className="w-8 h-8 rounded-full flex items-center justify-center shrink-0"
        style={{
          backgroundColor: `color-mix(in srgb, ${palette.ink} 16%, transparent)`,
          color: palette.ink,
        }}
      >
        {icon}
      </div>
      <div className="min-w-0 flex-1">
        <div
          className="text-[11px] font-medium leading-tight"
          style={{ color: `color-mix(in srgb, ${palette.ink} 86%, transparent)` }}
        >
          {label}
        </div>
        <div className="text-sm font-bold tabular-mono text-ink leading-snug truncate">
          {value}
        </div>
        {subtext && (
          <div className="text-[10px] text-ink-secondary tabular-mono truncate">{subtext}</div>
        )}
      </div>
    </Wrapper>
  );
};

export const OrganicWaveDivider: React.FC<{
  topColor?: string;
  bottomColor?: string;
  label?: string;
}> = ({
  topColor = 'var(--bg-canopy)',
  bottomColor = 'var(--bg-canvas)',
  label,
}) => (
  <div className="relative w-full h-9 overflow-hidden" style={{ backgroundColor: bottomColor }}>
    <svg
      viewBox="0 0 1200 44"
      preserveAspectRatio="none"
      className="w-full h-full block"
      aria-hidden="true"
    >
      <path
        d="M0,0 L1200,0 L1200,20 C1050,38 920,6 760,22 C600,38 440,6 280,22 C140,36 60,12 0,20 Z"
        fill={topColor}
      />
    </svg>
    {label && (
      <div className="absolute inset-x-0 bottom-0 flex justify-center">
        <span className="px-3 py-1 rounded-full bg-surface text-[10px] font-semibold uppercase tracking-[0.1em] text-ink-muted tabular-mono">
          {label}
        </span>
      </div>
    )}
  </div>
);

export type PunchDotState = 'CLEARED' | 'TODAY_ACTIVE' | 'TODAY_PENDING' | 'EMPTY';

export interface PunchCardCell {
  key: string;
  state: PunchDotState;
  title?: string;
}

export const PunchCardDotGrid: React.FC<{
  cells: PunchCardCell[];
  columns: number;
  title?: string;
  summaryLabel?: string;
  accentColor?: string;
}> = ({
  cells,
  columns,
  title,
  summaryLabel,
  accentColor = 'var(--accent-cobalt-bright)',
}) => (
  <div className="space-y-3">
    {(title || summaryLabel) && (
      <div className="flex items-center justify-between gap-2">
        {title && <span className="text-xs font-semibold text-ink">{title}</span>}
        {summaryLabel && (
          <span className="text-xs font-semibold tabular-mono" style={{ color: accentColor }}>
            {summaryLabel}
          </span>
        )}
      </div>
    )}
    <div
      className="grid gap-1.5 justify-between"
      style={{ gridTemplateColumns: `repeat(${columns}, minmax(0, 1fr))` }}
    >
      {cells.map((cell) => {
        const isCleared = cell.state === 'CLEARED';
        const isTodayActive = cell.state === 'TODAY_ACTIVE';
        const isTodayPending = cell.state === 'TODAY_PENDING';
        return (
          <div key={cell.key} className="flex items-center justify-center" title={cell.title ?? cell.key}>
            <span
              className="w-2.5 h-2.5 rounded-full transition-colors"
              style={{
                backgroundColor:
                  isCleared || isTodayActive ? accentColor : 'var(--border-strong)',
                opacity: cell.state === 'EMPTY' ? 0.35 : 1,
                boxShadow:
                  isTodayActive || isTodayPending
                    ? `0 0 0 2px var(--bg-surface), 0 0 0 3.5px ${accentColor}`
                    : undefined,
              }}
            />
          </div>
        );
      })}
    </div>
  </div>
);

export const SportPosterCard: React.FC<{
  template: CompetitionTemplate;
  onStart: () => void;
}> = ({ template, onStart }) => {
  const palette = TONE_STYLES[sportTone(template.sportCategory)];
  return (
    <button
      type="button"
      onClick={onStart}
      className="relative overflow-hidden rounded-[24px] p-5 text-left flex flex-col justify-between gap-4 transition-transform duration-150 hover:scale-[1.01] active:scale-[0.99]"
      style={{ backgroundColor: palette.bg }}
    >
      {/* Subtle geometric motif */}
      <svg
        width="84"
        height="84"
        viewBox="0 0 84 84"
        className="absolute -top-2 -right-2 pointer-events-none"
        aria-hidden="true"
      >
        {template.sportCategory === 'RUNNING' ? (
          <g fill={palette.ink} fillOpacity={0.14}>
            <rect x="22" y="14" width="52" height="10" rx="5" />
            <rect x="34" y="31" width="42" height="10" rx="5" />
            <rect x="14" y="48" width="58" height="10" rx="5" />
          </g>
        ) : template.sportCategory === 'STRENGTH' ? (
          <g stroke={palette.ink} strokeOpacity={0.16} fill="none">
            <circle cx="54" cy="28" r="18" strokeWidth="6" />
            <circle cx="54" cy="28" r="6" fill={palette.ink} fillOpacity={0.16} stroke="none" />
            <circle cx="28" cy="54" r="10" strokeWidth="4" />
          </g>
        ) : (
          <g fill={palette.ink} fillOpacity={0.14}>
            <circle cx="54" cy="22" r="11" />
            <circle cx="32" cy="36" r="7" />
            <circle cx="58" cy="52" r="9" />
          </g>
        )}
      </svg>

      <div className="space-y-3 relative z-10">
        <div
          className="w-10 h-10 rounded-full flex items-center justify-center"
          style={{
            backgroundColor: `color-mix(in srgb, ${palette.ink} 16%, transparent)`,
            color: palette.ink,
          }}
        >
          <SportIcon sport={template.sportCategory} />
        </div>
        <div className="space-y-1">
          <h2 className="text-base font-bold text-ink leading-snug">{template.name}</h2>
          <p className="text-xs font-medium tabular-mono" style={{ color: palette.ink }}>
            {formatWinCondition(template.winCondition)}
            {template.defaultTargetValue != null
              ? ` · ${formatMetricValue(template.defaultTargetValue, template.metricType, template.unitLabel)}`
              : ''}
          </p>
          {template.description && (
            <p className="text-xs text-ink-secondary line-clamp-2 pt-0.5">{template.description}</p>
          )}
        </div>
      </div>

      <div className="flex items-center justify-between gap-2 relative z-10 pt-1">
        <span className="text-xs tabular-mono text-ink-secondary">
          {template.defaultDurationHours >= 72
            ? `${Math.round(template.defaultDurationHours / 24)}d`
            : `${template.defaultDurationHours}h`}
        </span>
        <span
          className="inline-flex items-center gap-1 px-3 py-1 rounded-full text-xs font-bold"
          style={{ backgroundColor: palette.ink, color: 'var(--bg-canvas)' }}
        >
          <Play size={11} />
          Start
        </span>
      </div>
    </button>
  );
};
