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
  color = 'var(--primary)',
}) => {
  const pct = Math.max(fraction > 0 ? 3 : 0, Math.min(100, fraction * 100));
  return (
    <div style={{ width: '100%' }}>
      <div className="row-between" style={{ marginBottom: 5 }}>
        <span className="small muted">{label}</span>
        <span className="small tnum" style={{ fontWeight: 700 }}>
          {valueText}
        </span>
      </div>
      <div className="bar-track">
        <div className="bar-fill" style={{ width: `${pct}%`, background: color }} />
      </div>
    </div>
  );
};
