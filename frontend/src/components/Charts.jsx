import React from 'react';
import { humanize } from '../utils/format';

const BAR_COLORS = {
  OPEN: '#2563eb',
  IN_PROGRESS: '#0284c7',
  PENDING: '#d97706',
  RESOLVED: '#059669',
  CLOSED: '#64748b',
  CRITICAL: '#dc2626',
  HIGH: '#ea580c',
  MEDIUM: '#2563eb',
  LOW: '#64748b',
};

const PALETTE = ['#2563eb', '#0284c7', '#7c3aed', '#059669', '#d97706', '#dc2626', '#475569'];

export function HorizontalBars({ items = [], emptyText = 'No data available yet.' }) {
  if (!items.length) {
    return <p style={{ color: 'var(--text-muted)', fontSize: 13 }}>{emptyText}</p>;
  }
  const max = Math.max(...items.map((i) => i.count || 0), 1);
  return (
    <div>
      {items.map((item, idx) => {
        const pct = Math.round(((item.count || 0) / max) * 100);
        const color = BAR_COLORS[item.label] || PALETTE[idx % PALETTE.length];
        return (
          <div key={item.label} className="bar-row">
            <div className="bar-label" title={humanize(item.label)}>
              {humanize(item.label)}
            </div>
            <div className="bar-track">
              <div className="bar-fill" style={{ width: `${pct}%`, background: color }} />
            </div>
            <div className="bar-count">{item.count}</div>
          </div>
        );
      })}
    </div>
  );
}

export function SlaRing({ percent = 100, size = 136 }) {
  const clamped = Math.max(0, Math.min(100, Number(percent) || 0));
  const stroke = 13;
  const radius = (size - stroke) / 2;
  const circumference = 2 * Math.PI * radius;
  const offset = circumference - (clamped / 100) * circumference;
  const ringColor = clamped >= 90 ? '#059669' : clamped >= 75 ? '#d97706' : '#dc2626';

  return (
    <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', gap: 8 }}>
      <svg width={size} height={size} viewBox={`0 0 ${size} ${size}`}>
        <circle
          cx={size / 2}
          cy={size / 2}
          r={radius}
          fill="none"
          stroke="#e2e8f0"
          strokeWidth={stroke}
        />
        <circle
          cx={size / 2}
          cy={size / 2}
          r={radius}
          fill="none"
          stroke={ringColor}
          strokeWidth={stroke}
          strokeLinecap="round"
          strokeDasharray={circumference}
          strokeDashoffset={offset}
          transform={`rotate(-90 ${size / 2} ${size / 2})`}
          style={{ transition: 'stroke-dashoffset 0.5s ease' }}
        />
        <text
          x="50%"
          y="49%"
          dominantBaseline="middle"
          textAnchor="middle"
          fontSize="24"
          fontWeight="800"
          fill="#0f172a"
        >
          {clamped.toFixed(0)}%
        </text>
        <text
          x="50%"
          y="65%"
          dominantBaseline="middle"
          textAnchor="middle"
          fontSize="10.5"
          fontWeight="600"
          fill="#64748b"
        >
          SLA MET
        </text>
      </svg>
    </div>
  );
}
