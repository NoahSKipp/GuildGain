import React from 'react';

interface ProgressRingProps {
  progress: number;
  valueText: string;
  labelText: string;
  size?: number;
  strokeWidth?: number;
  color?: string;
}

export const ProgressRing: React.FC<ProgressRingProps> = ({
  progress,
  valueText,
  labelText,
  size = 88,
  strokeWidth = 10,
  color = 'var(--primary)',
}) => {
  const clamped = Math.max(0, Math.min(1, progress));
  const radius = (size - strokeWidth) / 2;
  const circumference = 2 * Math.PI * radius;
  const offset = circumference * (1 - clamped);
  const showMinArc = clamped > 0 ? Math.min(offset, circumference - 2) : circumference;

  return (
    <div style={{ position: 'relative', width: size, height: size, flexShrink: 0 }}>
      <svg width={size} height={size} style={{ transform: 'rotate(-90deg)', display: 'block' }}>
        <circle
          cx={size / 2}
          cy={size / 2}
          r={radius}
          fill="none"
          stroke="var(--surface-elevated)"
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
          strokeDashoffset={showMinArc}
          strokeLinecap="round"
          style={{ transition: 'stroke-dashoffset 0.65s cubic-bezier(0.2, 0, 0, 1)' }}
        />
      </svg>
      <div
        style={{
          position: 'absolute',
          inset: 0,
          display: 'flex',
          flexDirection: 'column',
          alignItems: 'center',
          justifyContent: 'center',
          textAlign: 'center',
          lineHeight: 1.15,
          gap: 2,
        }}
      >
        <span className="tnum" style={{ fontSize: Math.round(size * 0.21), fontWeight: 700, letterSpacing: '-0.02em' }}>
          {valueText}
        </span>
        <span className="muted" style={{ fontSize: Math.max(10, Math.round(size * 0.115)), fontWeight: 600 }}>
          {labelText}
        </span>
      </div>
    </div>
  );
};
