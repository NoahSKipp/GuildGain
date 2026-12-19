import React from 'react';

interface SparklineChartProps {
  points: number[];
  height?: number;
  color?: string;
}

export const SparklineChart: React.FC<SparklineChartProps> = ({
  points,
  height = 84,
  color = 'var(--primary)',
}) => {
  const data = points.length >= 2 ? points : [0, 0, 0, 0, 0, 0, 0];
  const width = 420;
  const pad = 10;
  const maxVal = Math.max(1, ...data);
  const stepX = width / (data.length - 1);

  const coords = data.map((val, i) => ({
    x: i * stepX,
    y: pad + (height - pad * 2) * (1 - val / maxVal),
  }));

  let lineD = `M ${coords[0]!.x} ${coords[0]!.y}`;
  for (let i = 1; i < coords.length; i++) {
    const prev = coords[i - 1]!;
    const curr = coords[i]!;
    const midX = (prev.x + curr.x) / 2;
    lineD += ` C ${midX} ${prev.y}, ${midX} ${curr.y}, ${curr.x} ${curr.y}`;
  }
  const areaD = `${lineD} L ${coords[coords.length - 1]!.x} ${height} L ${coords[0]!.x} ${height} Z`;
  const last = coords[coords.length - 1]!;

  return (
    <svg viewBox={`0 0 ${width} ${height}`} style={{ width: '100%', height, display: 'block' }}>
      <defs>
        <linearGradient id="sparkFill" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor={color} stopOpacity="0.3" />
          <stop offset="100%" stopColor={color} stopOpacity="0" />
        </linearGradient>
      </defs>
      <path d={areaD} fill="url(#sparkFill)" />
      <path d={lineD} fill="none" stroke={color} strokeWidth="3" strokeLinecap="round" strokeLinejoin="round" />
      <circle cx={last.x} cy={last.y} r="4.5" fill={color} />
    </svg>
  );
};
