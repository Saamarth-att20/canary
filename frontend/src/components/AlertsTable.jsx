import { useNavigate } from 'react-router-dom';
import { ChevronRight } from 'lucide-react';
import { bandColor, bandLabel, pillClass, relativeTime } from '../lib/format.js';

/**
 * Wiz-style alerts table. Dense rows, severity pill, relative time, score.
 * Optional expandable explanation under each row.
 */
export default function AlertsTable({ alerts, showExplanation = false }) {
  const navigate = useNavigate();

  if (alerts.length === 0) {
    return (
      <div className="card p-10 text-center text-xs text-bone-muted">
        No alerts to show.
      </div>
    );
  }

  return (
    <div className="card overflow-hidden">
      <table className="w-full">
        <thead>
          <tr className="border-b border-ink-700 bg-ink-850/50">
            <th className="px-4 py-2.5 text-left text-2xs uppercase tracking-wide font-medium text-bone-muted">Severity</th>
            <th className="px-4 py-2.5 text-left text-2xs uppercase tracking-wide font-medium text-bone-muted">Service</th>
            <th className="px-4 py-2.5 text-left text-2xs uppercase tracking-wide font-medium text-bone-muted">Summary</th>
            <th className="px-4 py-2.5 text-right text-2xs uppercase tracking-wide font-medium text-bone-muted">Score</th>
            <th className="px-4 py-2.5 text-right text-2xs uppercase tracking-wide font-medium text-bone-muted">Triggered</th>
            <th className="px-4 py-2.5" />
          </tr>
        </thead>
        <tbody>
          {alerts.map((a) => {
            const color = bandColor(a.severity);
            return (
              <tr
                key={a.id}
                onClick={() => navigate(`/services/${a.serviceId}`)}
                className={`border-b border-ink-700/50 last:border-0 row-hover cursor-pointer ${a.resolved ? 'opacity-50' : ''}`}
              >
                <td className="px-4 py-3">
                  <span className={`pill ${pillClass(a.severity)}`}>{bandLabel(a.severity)}</span>
                </td>
                <td className="px-4 py-3 font-mono text-xs text-bone">{a.service}</td>
                <td className="px-4 py-3 text-xs text-bone-dim max-w-md">
                  <div className="truncate">{a.summary}</div>
                  {showExplanation && a.explanation && (
                    <div className="text-2xs text-bone-muted mt-1 line-clamp-2">{a.explanation}</div>
                  )}
                </td>
                <td className="px-4 py-3 text-right font-mono text-sm tabular-nums" style={{ color }}>
                  {a.score}
                </td>
                <td className="px-4 py-3 text-right text-2xs text-bone-muted whitespace-nowrap">
                  {relativeTime(a.triggeredAt)}
                  {a.resolved && <span className="ml-1">· resolved</span>}
                </td>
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
