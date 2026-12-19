import React from 'react';
import { getLastSevenDayLabels } from '../lib/format';

interface SparklineChartProps {
  points: number[];
  height?: number;
  color?: string;
}

export const SparklineChart: React.FC<SparklineChartProps> = ({
  points,
  height = 116,
  color = 'var(--primary)',
}) => {
  const data = points.length === 7 ? points : [0, 0, 0, 0, 0, 0, 0];
  const labels = getLastSevenDayLabels();
  const maxVal = Math.max(1, ...data);

  return (
    <div className="bar-chart" role="img" aria-label="7-day activity chart">
      {data.map((val, idx) => {
        const isToday = idx === 6;
        const pct = val > 0 ? Math.max(10, Math.round((val / maxVal) * 100)) : 0;
        return (
          <div className="bar-col" key={idx} title={`${labels[idx]}: ${val.toFixed(1)} pts`}>
            <div className="bar-col-track" style={{ height }}>
              <div
                className="bar-col-fill"
                style={{
                  height: `${pct}%`,
                  background: isToday ? color : 'color-mix(in srgb, var(--primary) 42%, var(--surface-elevated))',
                }}
              />
            </div>
            <span className={`bar-col-label ${isToday ? 'today' : ''}`}>
              {labels[idx]}
            </span>
          </div>
        );
      })}
    </div>
  );
};
