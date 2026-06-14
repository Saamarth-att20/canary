import { useNavigate } from 'react-router-dom';
import { ChevronRight, ArrowUp, ArrowDown, Minus } from 'lucide-react';
import Sparkline from './Sparkline.jsx';
import { bandColor, bandLabel, pillClass } from '../lib/format.js';

/**
 * Wiz-style dense data table for services. Sortable header, severity pills,
 * inline sparkline, trend delta. Clicking a row drills into the service.
 */
export default function ServicesTable({ services, sortKey, sortDir, onSort }) {
  const navigate = useNavigate();

  const cols = [
    { key: 'name', label: 'Service', sortable: true, align: 'left' },
    { key: 'team', label: 'Team', sortable: true, align: 'left' },
    { key: 'band', label: 'Severity', sortable: true, align: 'left' },
    { key: 'score', label: 'Risk Score', sortable: true, align: 'right' },
    { key: 'delta', label: '7d Trend', sortable: true, align: 'right' },
    { key: 'spark', label: '', sortable: false, align: 'right' },
    { key: 'topFactor', label: 'Top Driver', sortable: true, align: 'left' },
    { key: 'chev', label: '', sortable: false, align: 'right' },
  ];

  function header(col) {
    if (!col.sortable) return <th key={col.key} className="px-4 py-2.5" />;
    const active = sortKey === col.key;
    return (
      <th
        key={col.key}
        onClick={() => onSort(col.key)}
        className={`px-4 py-2.5 text-2xs uppercase tracking-wide font-medium text-bone-muted cursor-pointer select-none hover:text-bone-dim ${
          col.align === 'right' ? 'text-right' : 'text-left'
        }`}
      >
        <span className="inline-flex items-center gap-1">
          {col.label}
          {active && (sortDir === 'asc' ? <ArrowUp size={11} /> : <ArrowDown size={11} />)}
        </span>
      </th>
    );
  }

  return (
    <div className="card overflow-hidden">
      <table className="w-full">
        <thead>
          <tr className="border-b border-ink-700 bg-ink-850/50">
            {cols.map(header)}
          </tr>
        </thead>
        <tbody>
          {services.map((s) => {
            const color = bandColor(s.band);
            const TrendIcon = s.delta > 2 ? ArrowUp : s.delta < -2 ? ArrowDown : Minus;
            const trendColor = s.delta > 2 ? '#F0436E' : s.delta < -2 ? '#4FB286' : '#646E80';
            return (
              <tr
                key={s.id}
                onClick={() => navigate(`/services/${s.id}`)}
                className="border-b border-ink-700/50 last:border-0 row-hover cursor-pointer"
              >
                <td className="px-4 py-3">
                  <div className="flex items-center gap-2.5">
                    <span className="w-1.5 h-1.5 rounded-full shrink-0" style={{ background: color }} />
                    <span className="font-mono text-xs text-bone">{s.name}</span>
                  </div>
                </td>
                <td className="px-4 py-3 text-xs text-bone-dim">{s.team}</td>
                <td className="px-4 py-3">
                  <span className={`pill ${pillClass(s.band)}`}>{bandLabel(s.band)}</span>
                </td>
                <td className="px-4 py-3 text-right">
                  <span className="font-mono text-sm tabular-nums" style={{ color }}>
                    {s.score}
                  </span>
                </td>
                <td className="px-4 py-3 text-right">
                  <span className="inline-flex items-center gap-1 font-mono text-2xs tabular-nums" style={{ color: trendColor }}>
                    <TrendIcon size={10} />
                    {s.delta >= 0 ? '+' : ''}{s.delta}
                  </span>
                </td>
                <td className="px-4 py-3">
                  <div className="flex justify-end">
                    <Sparkline data={(s.trend || []).slice(-14)} width={72} height={22} color={color} dot={false} />
                  </div>
                </td>
                <td className="px-4 py-3 text-xs text-bone-dim">{s.topFactor}</td>
                <td className="px-4 py-3 text-right">
                  <ChevronRight size={14} className="text-bone-muted inline" />
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}
