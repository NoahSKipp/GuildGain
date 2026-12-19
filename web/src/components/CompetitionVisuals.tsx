import React, { useState } from 'react';
import { Activity, Award, CalendarCheck2, Flame, TrendingUp, Trophy } from 'lucide-react';
import type {
  BreakdownRow,
  CompetitionAnalytics,
  CompetitionDetail,
  CompetitionFeedItem,
  DailySeriesPoint,
  HeadToHeadAnalytics,
} from '../lib/api';
import { formatMetricValue, formatRelativeTime } from '../lib/format';
import { Avatar } from './Avatar';

type Participant = CompetitionDetail['participants'][number];

function compactNumber(val: number, metricType: string): string {
  if (metricType === 'DISTANCE_KM') {
    return val % 1 === 0 ? val.toFixed(0) : val.toFixed(1);
  }
  if (val >= 10_000) return `${(val / 1000).toFixed(1)}k`;
  return val % 1 === 0 ? Math.round(val).toLocaleString('en-US') : val.toFixed(1);
}

function categoryMeta(row: BreakdownRow): {
  color: string;
  softBg: string;
  icon: React.ReactNode;
} {
  switch (row.category) {
    case 'TODAY':
      return {
        color: 'var(--cat-today)',
        softBg: 'rgba(232, 152, 94, 0.14)',
        icon: <Flame size={13} />,
      };
    case 'CONSISTENCY':
      return {
        color: 'var(--cat-consistency)',
        softBg: 'rgba(96, 165, 250, 0.14)',
        icon: <CalendarCheck2 size={13} />,
      };
    case 'PEAK':
      return {
        color: 'var(--cat-peak)',
        softBg: 'rgba(74, 222, 128, 0.14)',
        icon: <TrendingUp size={13} />,
      };
    case 'TOTAL':
      return {
        color: 'var(--accent-teal-arc)',
        softBg: 'var(--accent-teal-soft)',
        icon: <Trophy size={13} />,
      };
    default:
      return {
        color: 'var(--accent-teal-arc)',
        softBg: 'var(--accent-teal-soft)',
        icon: <Activity size={13} />,
      };
  }
}

export const AvatarProgressRing: React.FC<{
  name: string;
  avatarUrl: string | null;
  progress: number; // 0..1
  size?: number;
  strokeWidth?: number;
  color: string;
}> = ({ name, avatarUrl, progress, size = 76, strokeWidth = 5, color }) => {
  const clamped = Math.max(0, Math.min(1, progress));
  const radius = (size - strokeWidth) / 2;
  const circumference = 2 * Math.PI * radius;
  const offset = circumference * (1 - clamped);
  const dashOffset = clamped > 0 ? Math.min(offset, circumference - 2) : circumference;
  const avatarSize = size - strokeWidth * 2 - 8;

  return (
    <div
      className="relative inline-flex items-center justify-center shrink-0"
      style={{ width: size, height: size }}
      role="progressbar"
      aria-valuenow={Math.round(clamped * 100)}
      aria-valuemin={0}
      aria-valuemax={100}
      aria-label={`${name} ${Math.round(clamped * 100)}%`}
    >
      <svg width={size} height={size} className="block -rotate-90" aria-hidden="true">
        <circle
          cx={size / 2}
          cy={size / 2}
          r={radius}
          fill="none"
          stroke="var(--bg-subtle)"
          strokeWidth={strokeWidth}
        />
        <circle
          cx={size / 2}
          cy={size / 2}
          r={radius}
          fill="none"
          stroke={color}
          strokeWidth={strokeWidth}
          strokeDasharray={circumference}
          strokeDashoffset={dashOffset}
          strokeLinecap="round"
          className="transition-[stroke-dashoffset] duration-200 ease-out"
        />
      </svg>
      <div className="absolute inset-0 flex items-center justify-center">
        <Avatar name={name} avatarUrl={avatarUrl} size={avatarSize} />
      </div>
    </div>
  );
};

export const LiveStatusPill: React.FC<{ status: CompetitionDetail['status'] }> = ({ status }) => {
  const isLive = status === 'ACTIVE';
  const label = isLive ? 'LIVE' : status === 'COMPLETED' ? 'FINAL' : status;
  return (
    <span
      className={`inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full border text-[11px] font-medium uppercase tracking-[0.06em] ${
        isLive
          ? 'bg-teal-soft text-teal border-[var(--accent-teal-border)]'
          : 'bg-subtle text-ink-secondary border-hairline'
      }`}
    >
      {isLive && (
        <span
          className="w-1.5 h-1.5 rounded-full bg-teal shrink-0"
          aria-hidden="true"
        />
      )}
      {label}
    </span>
  );
};

export const SplitMomentumBar: React.FC<{
  leadSummary: string;
  label: string;
  leftPct: number;
  rightPct: number;
}> = ({ leadSummary, label, leftPct, rightPct }) => {
  const safeLeft = Math.max(0, Math.min(100, leftPct));
  const safeRight = Math.max(0, Math.min(100, rightPct));
  return (
    <div className="space-y-2">
      <div className="text-center text-sm font-semibold text-ink">{leadSummary}</div>
      <div className="flex items-center justify-between text-xs tabular-mono">
        <span className="font-semibold text-teal">{safeLeft}%</span>
        <span className="text-ink-muted font-sans">{label}</span>
        <span className="font-semibold text-opponent">{safeRight}%</span>
      </div>
      <div
        className="flex h-2 w-full rounded-full overflow-hidden gap-[2px] bg-canvas"
        role="img"
        aria-label={`${label}: ${safeLeft}% versus ${safeRight}%`}
      >
        <div
          className="h-full rounded-l-full transition-[width] duration-200 ease-out"
          style={{ width: `${safeLeft}%`, backgroundColor: 'var(--accent-teal-arc)' }}
        />
        <div
          className="h-full rounded-r-full transition-[width] duration-200 ease-out"
          style={{ width: `${safeRight}%`, backgroundColor: 'var(--accent-opponent)' }}
        />
      </div>
    </div>
  );
};

export const MirroredBreakdownCard: React.FC<{
  leftParticipant: Participant;
  rightParticipant: Participant;
  rows: BreakdownRow[];
  title?: string;
}> = ({ leftParticipant, rightParticipant, rows, title = 'Head-to-head breakdown' }) => {
  if (rows.length === 0) return null;

  return (
    <section className="gg-panel overflow-hidden" aria-label={title}>
      <div className="px-5 py-3 border-b border-hairline flex items-center justify-between gap-3">
        <div className="flex items-center gap-2 min-w-0">
          <Avatar name={leftParticipant.displayName} avatarUrl={leftParticipant.avatarUrl} size={22} />
          <span className="text-xs font-medium text-ink truncate">{leftParticipant.displayName}</span>
        </div>
        <h3 className="text-xs font-medium uppercase tracking-[0.06em] text-ink-muted shrink-0">
          {title}
        </h3>
        <div className="flex items-center gap-2 min-w-0">
          <span className="text-xs font-medium text-ink truncate">{rightParticipant.displayName}</span>
          <Avatar name={rightParticipant.displayName} avatarUrl={rightParticipant.avatarUrl} size={22} />
        </div>
      </div>

      <div className="divide-y divide-hairline">
        {rows.map((row) => {
          const denom = Math.max(row.maxValue, 1);
          const leftPct = row.leftValue > 0 ? Math.max(4, Math.min(100, (row.leftValue / denom) * 100)) : 0;
          const rightPct = row.rightValue > 0 ? Math.max(4, Math.min(100, (row.rightValue / denom) * 100)) : 0;
          const meta = categoryMeta(row);
          const leftLeads = row.leftValue > row.rightValue;
          const rightLeads = row.rightValue > row.leftValue;

          return (
            <div key={row.key} className="px-5 py-3.5 space-y-2">
              <div className="flex items-center justify-between gap-3 tabular-mono text-xs">
                <div className="flex items-baseline gap-1">
                  <span className={`font-semibold ${leftLeads ? 'text-ink' : 'text-ink-secondary'}`}>
                    {compactNumber(row.leftValue, row.metricType)}
                  </span>
                  {row.capValue != null && row.capValue > 0 && (
                    <span className="text-ink-muted">/{compactNumber(row.capValue, row.metricType)}</span>
                  )}
                </div>

                <span className="font-sans text-[11px] font-medium text-ink-secondary uppercase tracking-[0.04em]">
                  {row.label}
                </span>

                <div className="flex items-baseline gap-1">
                  <span className={`font-semibold ${rightLeads ? 'text-ink' : 'text-ink-secondary'}`}>
                    {compactNumber(row.rightValue, row.metricType)}
                  </span>
                  {row.capValue != null && row.capValue > 0 && (
                    <span className="text-ink-muted">/{compactNumber(row.capValue, row.metricType)}</span>
                  )}
                </div>
              </div>

              <div className="grid grid-cols-[minmax(0,1fr)_auto_minmax(0,1fr)] items-center gap-2.5">
                {/* Left track radiates leftward from center badge */}
                <div className="h-2 w-full rounded-full bg-subtle overflow-hidden flex justify-end">
                  <div
                    className="h-full rounded-full transition-[width] duration-200 ease-out"
                    style={{ width: `${leftPct}%`, backgroundColor: meta.color }}
                  />
                </div>

                <div
                  className="w-7 h-7 rounded-full flex items-center justify-center border border-hairline shrink-0"
                  style={{ backgroundColor: meta.softBg, color: meta.color }}
                  aria-hidden="true"
                >
                  {meta.icon}
                </div>

                {/* Right track radiates rightward from center badge */}
                <div className="h-2 w-full rounded-full bg-subtle overflow-hidden flex justify-start">
                  <div
                    className="h-full rounded-full transition-[width] duration-200 ease-out"
                    style={{ width: `${rightPct}%`, backgroundColor: meta.color, opacity: rightLeads || !leftLeads ? 0.92 : 0.65 }}
                  />
                </div>
              </div>
            </div>
          );
        })}
      </div>
    </section>
  );
};

export const HeadToHeadMatchupCard: React.FC<{
  competition: CompetitionDetail;
  analytics: CompetitionAnalytics;
  h2h: HeadToHeadAnalytics;
  currentUserId?: string;
  compact?: boolean;
  actions?: React.ReactNode;
}> = ({ competition, analytics, h2h, currentUserId, compact = false, actions }) => {
  const left = competition.participants.find((p) => p.userId === h2h.leftUserId) ?? competition.participants[0];
  const right = competition.participants.find((p) => p.userId === h2h.rightUserId) ?? competition.participants[1];
  if (!left || !right) return null;

  const leftIsMe = Boolean(currentUserId && left.userId === currentUserId);
  const rightIsMe = Boolean(currentUserId && right.userId === currentUserId);

  return (
    <section className={compact ? 'space-y-5' : 'gg-panel overflow-hidden'} aria-label="Head-to-head matchup">
      <div className={compact ? 'space-y-5' : 'p-6 space-y-6'}>
        <div className="flex items-center justify-between gap-2">
          <div className="text-xs font-medium uppercase tracking-[0.08em] text-ink-muted tabular-mono">
            {analytics.timeProgress.dayLabel}
            {competition.guildName ? ` · ${competition.guildName}` : ''}
          </div>
          <LiveStatusPill status={competition.status} />
        </div>

        {/* Symmetrical 2-Player Ring Stage */}
        <div className="grid grid-cols-[minmax(0,1fr)_auto_minmax(0,1fr)] items-center gap-3 sm:gap-5">
          {/* Left Player */}
          <div className="flex flex-col items-center text-center gap-2 min-w-0">
            <AvatarProgressRing
              name={left.displayName}
              avatarUrl={left.avatarUrl}
              progress={h2h.leftGoalPct / 100}
              size={compact ? 72 : 84}
              strokeWidth={compact ? 5 : 6}
              color="var(--accent-teal-arc)"
            />
            <div className="space-y-0.5 min-w-0 w-full">
              <div className="text-[10px] font-medium uppercase tracking-[0.08em] text-ink-muted">
                {competition.targetValue ? `${Math.round(h2h.leftGoalPct)}% goal` : 'Total'}
              </div>
              <div className={`${compact ? 'text-xl' : 'text-2xl'} font-semibold tabular-mono text-teal leading-tight`}>
                {formatMetricValue(left.currentValue, competition.metricType, competition.unitLabel)}
              </div>
              <div className="text-sm font-semibold text-ink truncate">
                {leftIsMe ? 'You' : left.displayName}
              </div>
              <div className="text-[11px] tabular-mono text-ink-muted truncate">
                Lvl {left.level} · Today {compactNumber(h2h.leftTodayValue, competition.metricType)}
              </div>
            </div>
          </div>

          {/* Center Series Record */}
          <div className="flex flex-col items-center justify-center px-2 text-center">
            <div className={`${compact ? 'text-xl' : 'text-2xl'} font-semibold tabular-mono tracking-tight text-ink whitespace-nowrap`}>
              {h2h.seriesRecord.leftWins}-{h2h.seriesRecord.rightWins}-{h2h.seriesRecord.ties}
            </div>
            <div className="text-[11px] font-medium text-ink-muted mt-0.5">Daily series</div>
            {competition.calculatedXpPool > 0 && (
              <span className="gg-xp-chip mt-2">{competition.calculatedXpPool} XP</span>
            )}
          </div>

          {/* Right Player */}
          <div className="flex flex-col items-center text-center gap-2 min-w-0">
            <AvatarProgressRing
              name={right.displayName}
              avatarUrl={right.avatarUrl}
              progress={h2h.rightGoalPct / 100}
              size={compact ? 72 : 84}
              strokeWidth={compact ? 5 : 6}
              color="var(--accent-opponent)"
            />
            <div className="space-y-0.5 min-w-0 w-full">
              <div className="text-[10px] font-medium uppercase tracking-[0.08em] text-ink-muted">
                {competition.targetValue ? `${Math.round(h2h.rightGoalPct)}% goal` : 'Total'}
              </div>
              <div className={`${compact ? 'text-xl' : 'text-2xl'} font-semibold tabular-mono text-opponent leading-tight`}>
                {formatMetricValue(right.currentValue, competition.metricType, competition.unitLabel)}
              </div>
              <div className="text-sm font-semibold text-ink truncate">
                {rightIsMe ? 'You' : right.displayName}
              </div>
              <div className="text-[11px] tabular-mono text-ink-muted truncate">
                Lvl {right.level} · Today {compactNumber(h2h.rightTodayValue, competition.metricType)}
              </div>
            </div>
          </div>
        </div>

        {/* Win-Probability Tug-of-War Split Bar */}
        <SplitMomentumBar
          leadSummary={h2h.leadSummary}
          label={h2h.winOutlook.label}
          leftPct={h2h.winOutlook.leftPct}
          rightPct={h2h.winOutlook.rightPct}
        />

        {actions && <div className="pt-1 flex flex-wrap items-center gap-2">{actions}</div>}
      </div>
    </section>
  );
};

export const ProportionalRaceTrack: React.FC<{
  participants: Participant[];
  metricType: string;
  targetValue: number | null;
  unitLabel?: string | null;
  currentUserId?: string;
  elapsedPct?: number;
  dayLabel?: string;
  maxMarkers?: number;
}> = ({
  participants,
  metricType,
  targetValue,
  unitLabel,
  currentUserId,
  elapsedPct,
  dayLabel,
  maxMarkers = 6,
}) => {
  if (participants.length === 0) {
    return (
      <p className="text-sm text-ink-secondary py-2">
        No participants have logged progress yet.
      </p>
    );
  }

  const sorted = [...participants].sort((a, b) => a.rank - b.rank);
  const leaderValue = sorted[0]?.currentValue ?? 0;
  const maxValue = Math.max(targetValue ?? 0, ...sorted.map((p) => p.currentValue), 1);
  const markers = sorted.slice(0, maxMarkers);

  return (
    <div className="space-y-4" aria-label="Proportional race track">
      <div className="flex items-center justify-between gap-2 text-xs">
        <span className="uppercase tracking-[0.06em] font-medium text-ink-muted">
          {targetValue ? 'Finish-line race track' : 'Pace vs. leader'}
        </span>
        <span className="tabular-mono text-ink-secondary">
          {targetValue
            ? `Goal: ${formatMetricValue(targetValue, metricType, unitLabel)}`
            : `Leader: ${formatMetricValue(leaderValue, metricType, unitLabel)}`}
        </span>
      </div>

      {/* Horizontal Finish-Line Track with 25/50/75/100 milestone ticks */}
      <div className="space-y-2.5">
        <div className="relative pt-1 pb-6">
          <div className="relative h-2.5 w-full rounded-full bg-subtle border border-hairline">
            {[25, 50, 75].map((tick) => (
              <div
                key={tick}
                className="absolute top-0 bottom-0 w-px bg-border-strong/60"
                style={{ left: `${tick}%` }}
                aria-hidden="true"
              />
            ))}
            {/* Draw leading progress rail up to leader */}
            <div
              className="h-full rounded-full transition-[width] duration-200 ease-out"
              style={{
                width: `${Math.max(0, Math.min(100, (leaderValue / maxValue) * 100))}%`,
                backgroundColor: 'var(--accent-teal-soft)',
              }}
            />

            {/* Contender markers */}
            {[...markers].reverse().map((p) => {
              const pct = Math.max(2, Math.min(98, (p.currentValue / maxValue) * 100));
              const isLeader = p.rank === 1;
              const isMe = Boolean(currentUserId && p.userId === currentUserId);
              const ringColor = isLeader
                ? 'var(--accent-amber-arc)'
                : isMe
                  ? 'var(--accent-teal-arc)'
                  : 'var(--accent-opponent)';
              const initial = (p.displayName || p.username).slice(0, 1).toUpperCase();
              return (
                <div
                  key={p.userId}
                  className="absolute top-1/2 -translate-y-1/2 -translate-x-1/2 w-6 h-6 rounded-full flex items-center justify-center text-[10px] font-semibold bg-surface text-ink border-2 transition-[left] duration-200 ease-out"
                  style={{ left: `${pct}%`, borderColor: ringColor, zIndex: isLeader ? 3 : isMe ? 2 : 1 }}
                  title={`${p.displayName}: ${formatMetricValue(p.currentValue, metricType, unitLabel)}`}
                >
                  {initial}
                </div>
              );
            })}
          </div>

          <div className="absolute left-0 right-0 bottom-0 flex justify-between text-[10px] tabular-mono text-ink-muted">
            <span>0%</span>
            <span>25%</span>
            <span>50%</span>
            <span>75%</span>
            <span>{targetValue ? 'Goal' : 'Lead'}</span>
          </div>
        </div>

        {/* Optional elapsed time bar */}
        {elapsedPct != null && (
          <div className="space-y-1 pt-1">
            <div className="flex items-center justify-between text-[11px] tabular-mono text-ink-muted">
              <span>{dayLabel ?? 'Elapsed time'}</span>
              <span>{Math.round(elapsedPct)}% elapsed</span>
            </div>
            <div className="h-1 w-full rounded-full bg-subtle overflow-hidden">
              <div
                className="h-full rounded-full bg-ink-muted/60 transition-[width] duration-200 ease-out"
                style={{ width: `${Math.max(0, Math.min(100, elapsedPct))}%` }}
              />
            </div>
          </div>
        )}
      </div>

      {/* Compact contender ledger */}
      <div className="divide-y divide-hairline border-t border-hairline">
        {markers.map((p) => {
          const isLeader = p.rank === 1;
          const isMe = Boolean(currentUserId && p.userId === currentUserId);
          const pct = Math.max(p.currentValue > 0 ? 3 : 0, Math.min(100, (p.currentValue / maxValue) * 100));
          const gap = Math.max(0, leaderValue - p.currentValue);
          const color = isLeader
            ? 'var(--accent-amber-arc)'
            : isMe
              ? 'var(--accent-teal-arc)'
              : 'var(--accent-opponent)';

          return (
            <div key={p.userId} className="py-2.5 flex items-center gap-3">
              <span className={`w-5 text-xs tabular-mono font-semibold text-right shrink-0 ${isLeader ? 'text-amber' : 'text-ink-muted'}`}>
                {p.rank}
              </span>
              <Avatar name={p.displayName} avatarUrl={p.avatarUrl} size={26} />
              <div className="flex-1 min-w-0 space-y-1">
                <div className="flex items-baseline justify-between gap-2 text-xs">
                  <span className="font-medium text-ink truncate">
                    {p.displayName}
                    {isMe && <span className="ml-1 text-ink-muted font-normal">(You)</span>}
                  </span>
                  <div className="flex items-baseline gap-2 tabular-mono shrink-0">
                    {!isLeader && gap > 0 && (
                      <span className="text-ink-muted hidden sm:inline">
                        -{formatMetricValue(gap, metricType, unitLabel)}
                      </span>
                    )}
                    <span className={`font-medium ${isLeader ? 'text-amber' : 'text-ink-secondary'}`}>
                      {formatMetricValue(p.currentValue, metricType, unitLabel)}
                    </span>
                  </div>
                </div>
                <div className="h-1.5 w-full rounded-full bg-subtle overflow-hidden">
                  <div
                    className="h-full rounded-full transition-[width] duration-200 ease-out"
                    style={{ width: `${pct}%`, backgroundColor: color }}
                  />
                </div>
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
};

export const CompetitionTrajectoryChart: React.FC<{
  series: DailySeriesPoint[];
  participants: Participant[];
  metricType: string;
  unitLabel?: string | null;
  currentUserId?: string;
}> = ({ series, participants, metricType, unitLabel, currentUserId }) => {
  const [mode, setMode] = useState<'daily' | 'cumulative'>('daily');
  if (series.length === 0) return null;

  const participantById = new Map(participants.map((p) => [p.userId, p]));
  const trackedIds = Object.keys(series[0]?.values ?? {}).slice(0, 4);
  if (trackedIds.length === 0) return null;

  const colorForUser = (uid: string, idx: number): string => {
    if (currentUserId && uid === currentUserId) return 'var(--accent-teal-arc)';
    const p = participantById.get(uid);
    if (trackedIds.length === 2) {
      return currentUserId
        ? 'var(--accent-opponent)'
        : idx === 0
          ? 'var(--accent-teal-arc)'
          : 'var(--accent-opponent)';
    }
    if (p?.rank === 1) return 'var(--accent-amber-arc)';
    const palette = ['var(--accent-teal-arc)', 'var(--accent-opponent)', 'var(--cat-consistency)', 'var(--cat-today)'];
    return palette[idx % palette.length]!;
  };

  const width = 620;
  const height = 180;
  const padL = 12;
  const padR = 12;
  const padT = 16;
  const padB = 28;
  const innerW = width - padL - padR;
  const innerH = height - padT - padB;

  const maxData = series.reduce((m, pt) => {
    const src = mode === 'daily' ? pt.values : pt.cumulative;
    const localMax = trackedIds.reduce((lm, uid) => Math.max(lm, src[uid] ?? 0), 0);
    const targetRef = mode === 'daily' ? pt.dailyTarget ?? 0 : 0;
    return Math.max(m, localMax, targetRef);
  }, 0);
  const yMax = Math.max(maxData, 1);

  const dailyTarget = series[0]?.dailyTarget ?? null;
  const groupW = innerW / Math.max(series.length, 1);
  const barGap = 4;
  const barW = Math.max(6, Math.min(22, (groupW * 0.62 - barGap * (trackedIds.length - 1)) / Math.max(trackedIds.length, 1)));

  const xForIndex = (i: number) =>
    series.length === 1 ? padL + innerW / 2 : padL + (i / (series.length - 1)) * innerW;
  const yForValue = (v: number) => padT + innerH - (v / yMax) * innerH;

  return (
    <section className="gg-panel overflow-hidden" aria-label="Progress trajectory">
      <div className="px-5 py-3 border-b border-hairline flex flex-wrap items-center justify-between gap-2">
        <h3 className="text-xs font-medium uppercase tracking-[0.06em] text-ink-muted">
          Trajectory
        </h3>
        <div className="inline-flex p-0.5 rounded-sm bg-canvas border border-hairline text-[11px]">
          {(['daily', 'cumulative'] as const).map((tab) => (
            <button
              key={tab}
              type="button"
              onClick={() => setMode(tab)}
              className={`px-2.5 py-1 rounded-sm font-medium capitalize transition-colors duration-150 ${
                mode === tab ? 'bg-subtle text-ink' : 'text-ink-muted hover:text-ink-secondary'
              }`}
            >
              {tab}
            </button>
          ))}
        </div>
      </div>

      <div className="p-4 space-y-3">
        <svg viewBox={`0 0 ${width} ${height}`} className="w-full h-auto overflow-visible" role="img" aria-label={`${mode} progress chart`}>
          {/* Baseline */}
          <line
            x1={padL}
            y1={padT + innerH}
            x2={width - padR}
            y2={padT + innerH}
            stroke="var(--border-hairline)"
            strokeWidth={1}
          />
          <line
            x1={padL}
            y1={padT + innerH / 2}
            x2={width - padR}
            y2={padT + innerH / 2}
            stroke="var(--border-hairline)"
            strokeWidth={1}
            strokeDasharray="3 4"
          />

          {/* Daily quota guide */}
          {mode === 'daily' && dailyTarget != null && dailyTarget > 0 && (
            <line
              x1={padL}
              y1={yForValue(dailyTarget)}
              x2={width - padR}
              y2={yForValue(dailyTarget)}
              stroke="var(--accent-teal-border)"
              strokeWidth={1.2}
              strokeDasharray="4 4"
            />
          )}

          {mode === 'daily' ? (
            series.map((pt, i) => {
              const groupCenter = padL + groupW * i + groupW / 2;
              const totalBarsW = trackedIds.length * barW + (trackedIds.length - 1) * barGap;
              const startX = groupCenter - totalBarsW / 2;

              return (
                <g key={pt.dateKey}>
                  {trackedIds.map((uid, uIdx) => {
                    const val = pt.values[uid] ?? 0;
                    const h = val > 0 ? Math.max(4, (val / yMax) * innerH) : 2;
                    const x = startX + uIdx * (barW + barGap);
                    const y = padT + innerH - h;
                    return (
                      <rect
                        key={uid}
                        x={x}
                        y={y}
                        width={barW}
                        height={h}
                        rx={3}
                        fill={val > 0 ? colorForUser(uid, uIdx) : 'var(--bg-subtle)'}
                      >
                        <title>
                          {participantById.get(uid)?.displayName ?? 'Player'} ({pt.label}):{' '}
                          {formatMetricValue(val, metricType, unitLabel)}
                        </title>
                      </rect>
                    );
                  })}
                  <text
                    x={groupCenter}
                    y={height - 8}
                    textAnchor="middle"
                    fill="var(--text-muted)"
                    fontSize={11}
                    fontFamily="JetBrains Mono, monospace"
                  >
                    {pt.label}
                  </text>
                </g>
              );
            })
          ) : (
            <>
              {trackedIds.map((uid, uIdx) => {
                const color = colorForUser(uid, uIdx);
                const points = series
                  .map((pt, i) => `${xForIndex(i)},${yForValue(pt.cumulative[uid] ?? 0)}`)
                  .join(' ');
                const lastIdx = series.length - 1;
                const lastPt = series[lastIdx]!;
                return (
                  <g key={uid}>
                    {series.length > 1 && (
                      <polyline
                        fill="none"
                        stroke={color}
                        strokeWidth={2.5}
                        strokeLinecap="round"
                        strokeLinejoin="round"
                        points={points}
                      />
                    )}
                    <circle
                      cx={xForIndex(lastIdx)}
                      cy={yForValue(lastPt.cumulative[uid] ?? 0)}
                      r={4.5}
                      fill={color}
                      stroke="var(--bg-surface)"
                      strokeWidth={1.5}
                    />
                  </g>
                );
              })}
              {series.map((pt, i) => (
                <text
                  key={pt.dateKey}
                  x={xForIndex(i)}
                  y={height - 8}
                  textAnchor="middle"
                  fill="var(--text-muted)"
                  fontSize={11}
                  fontFamily="JetBrains Mono, monospace"
                >
                  {pt.label}
                </text>
              ))}
            </>
          )}
        </svg>

        {/* Tabular legend */}
        <div className="flex flex-wrap items-center justify-between gap-3 pt-1 border-t border-hairline text-xs">
          <div className="flex flex-wrap items-center gap-3">
            {trackedIds.map((uid, idx) => {
              const p = participantById.get(uid);
              if (!p) return null;
              return (
                <span key={uid} className="inline-flex items-center gap-1.5 text-ink-secondary">
                  <span
                    className="w-2.5 h-2.5 rounded-full shrink-0"
                    style={{ backgroundColor: colorForUser(uid, idx) }}
                    aria-hidden="true"
                  />
                  <span className="truncate max-w-[120px]">
                    {currentUserId && uid === currentUserId ? 'You' : p.displayName}
                  </span>
                </span>
              );
            })}
          </div>
          {mode === 'daily' && dailyTarget != null && dailyTarget > 0 && (
            <span className="tabular-mono text-ink-muted">
              Target/day: {formatMetricValue(dailyTarget, metricType, unitLabel)}
            </span>
          )}
        </div>
      </div>
    </section>
  );
};

export const CompetitionActivityFeed: React.FC<{
  items: CompetitionFeedItem[];
  unitLabel?: string | null;
}> = ({ items, unitLabel }) => {
  if (items.length === 0) return null;

  return (
    <section className="gg-panel overflow-hidden" aria-label="Recent competition logs">
      <div className="px-5 py-3 border-b border-hairline flex items-center justify-between">
        <h3 className="text-xs font-medium uppercase tracking-[0.06em] text-ink-muted">
          Recent activity
        </h3>
        <span className="text-[11px] tabular-mono text-ink-muted">{items.length} logs</span>
      </div>

      <div className="divide-y divide-hairline">
        {items.map((item) => (
          <div key={item.id} className="px-5 py-3 flex items-center justify-between gap-3">
            <div className="flex items-center gap-3 min-w-0">
              <Avatar name={item.displayName} avatarUrl={item.avatarUrl} size={28} />
              <div className="min-w-0">
                <div className="text-sm text-ink truncate">
                  <span className="font-medium">{item.displayName}</span>
                  {item.exerciseName && (
                    <span className="text-ink-secondary"> · {item.exerciseName}</span>
                  )}
                </div>
                <div className="text-[11px] text-ink-muted">
                  {item.source === 'HEALTH_CONNECT' ? 'Health Connect' : 'Manual'} ·{' '}
                  {formatRelativeTime(item.recordedAt)}
                </div>
              </div>
            </div>
            <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-sm bg-teal-soft text-teal text-xs font-medium tabular-mono shrink-0">
              <Award size={11} />+{formatMetricValue(item.value, item.metricType, unitLabel)}
            </span>
          </div>
        ))}
      </div>
    </section>
  );
};
