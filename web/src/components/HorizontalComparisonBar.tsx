import React from 'react';

interface HorizontalComparisonBarProps {
  label: string;
  valueText: string;
  fraction: number;
  color?: string;
}

export const HorizontalComparisonBar: React.FC<HorizontalComparisonBarProps> = ({
  label,
  valueText,
  fraction,
  color = 'var(--accent-teal-arc)',
}) => {
  const clamped = Math.max(0, Math.min(1, fraction));
  const pct = clamped > 0 ? Math.max(2.5, clamped * 100) : 0;

  return (
    <div className="w-full">
      <div className="flex items-center justify-between gap-2 mb-1.5">
        <span className="text-xs text-ink-secondary truncate">{label}</span>
        <span className="text-xs font-medium text-ink tabular-mono shrink-0">{valueText}</span>
      </div>
      <div className="h-1.5 w-full rounded-full bg-subtle overflow-hidden">
        <div
          className="h-full rounded-full transition-[width] duration-200 ease-out"
          style={{ width: `${pct}%`, backgroundColor: color }}
        />
      </div>
    </div>
  );
};
