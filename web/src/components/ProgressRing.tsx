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
  size = 112,
  strokeWidth = 10,
  color = 'var(--accent-teal-arc)',
}) => {
  const clamped = Math.max(0, Math.min(1, progress));
  const radius = (size - strokeWidth) / 2;
  const circumference = 2 * Math.PI * radius;
  const offset = circumference * (1 - clamped);
  const dashOffset = clamped > 0 ? Math.min(offset, circumference - 2) : circumference;

  return (
    <div
      className="relative shrink-0"
      style={{ width: size, height: size }}
      role="progressbar"
      aria-valuenow={Math.round(clamped * 100)}
      aria-valuemin={0}
      aria-valuemax={100}
      aria-label={`${valueText} ${labelText}`}
    >
      <svg
        width={size}
        height={size}
        className="block -rotate-90"
        aria-hidden="true"
      >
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
      <div className="absolute inset-0 flex flex-col items-center justify-center text-center leading-tight gap-0.5">
        <span
          className="tabular-mono font-semibold tracking-tight text-ink"
          style={{ fontSize: Math.max(15, Math.round(size * 0.21)) }}
        >
          {valueText}
        </span>
        <span
          className="text-ink-secondary font-medium"
          style={{ fontSize: Math.max(11, Math.round(size * 0.105)) }}
        >
          {labelText}
        </span>
      </div>
    </div>
  );
};
