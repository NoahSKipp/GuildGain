import React from 'react';
import type { CompetitionDetail } from '../lib/api';
import { formatMetricValue } from '../lib/format';
import { Avatar } from './Avatar';

interface RaceTrackProps {
  participants: CompetitionDetail['participants'];
  metricType: string;
  targetValue: number | null;
  currentUserId?: string;
  maxRows?: number;
}

export const RaceTrack: React.FC<RaceTrackProps> = ({
  participants,
  metricType,
  targetValue,
  currentUserId,
  maxRows = 5,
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
  const maxValue = Math.max(
    targetValue ?? 0,
    ...sorted.map((p) => p.currentValue),
    1,
  );
  const shown = sorted.slice(0, maxRows);

  return (
    <div className="space-y-3" role="list" aria-label="Head-to-head race track">
      <div className="flex items-center justify-between text-xs text-ink-muted">
        <span className="uppercase tracking-[0.06em] font-medium">Head-to-head pace</span>
        <span className="tabular-mono">
          {targetValue ? `Goal: ${formatMetricValue(targetValue, metricType)}` : `Leader: ${formatMetricValue(maxValue, metricType)}`}
        </span>
      </div>

      <div className="divide-y divide-hairline border-t border-hairline">
        {shown.map((p) => {
          const pct = Math.max(p.currentValue > 0 ? 3 : 0, Math.min(100, (p.currentValue / maxValue) * 100));
          const isLeader = p.rank === 1;
          const isMe = Boolean(currentUserId && p.userId === currentUserId);
          const barColor = isLeader ? 'var(--accent-amber-arc)' : isMe ? 'var(--accent-teal-arc)' : 'var(--text-muted)';
          const gap = Math.max(0, leaderValue - p.currentValue);

          return (
            <div key={p.userId} className="py-3 flex items-center gap-3" role="listitem">
              <span
                className={`w-5 text-xs tabular-mono font-semibold text-right shrink-0 ${
                  isLeader ? 'text-amber' : 'text-ink-muted'
                }`}
              >
                {p.rank}
              </span>
              <Avatar name={p.displayName} avatarUrl={p.avatarUrl} size={28} />
              <div className="flex-1 min-w-0">
                <div className="flex items-baseline justify-between gap-2 mb-1.5">
                  <span className="text-sm font-medium text-ink truncate">
                    {p.displayName}
                    {isMe && <span className="ml-1.5 text-xs text-ink-muted font-normal">(You)</span>}
                  </span>
                  <div className="flex items-baseline gap-2 shrink-0 tabular-mono text-xs">
                    {!isLeader && gap > 0 && (
                      <span className="hidden sm:inline text-ink-muted">
                        -{formatMetricValue(gap, metricType)}
                      </span>
                    )}
                    <span className={`font-medium ${isLeader ? 'text-amber' : 'text-ink-secondary'}`}>
                      {formatMetricValue(p.currentValue, metricType)}
                    </span>
                  </div>
                </div>
                <div className="relative h-1.5 w-full rounded-full bg-subtle overflow-hidden">
                  <div
                    className="h-full rounded-full transition-[width] duration-200 ease-out"
                    style={{ width: `${pct}%`, backgroundColor: barColor }}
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
