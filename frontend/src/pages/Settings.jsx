import { useEffect, useState } from 'react';
import TopBar from '../components/TopBar.jsx';
import Card from '../components/Card.jsx';
import { useAuth } from '../lib/AuthContext.jsx';
import { auditLog } from '../lib/api.js';

const WEIGHTS = [
  ['On-Call Load', 0.20], ['PR Churn', 0.18], ['Review Depth', 0.14],
  ['Jira Reopen Rate', 0.13], ['Comms Stress', 0.13], ['Commit Velocity', 0.12],
  ['After-Hours', 0.10],
];

const ROUTING = [
  { sev: 'Critical', channel: '#canary-alerts + PagerDuty', color: '#F0436E' },
  { sev: 'Medium', channel: '#canary-alerts (daily digest)', color: '#F5C04E' },
  { sev: 'Low', channel: 'No alerts', color: '#646E80' },
];

export default function Settings() {
  const { authRequired } = useAuth();
  const [audit, setAudit] = useState([]);

  useEffect(() => {
    if (!authRequired) return;
    auditLog.recent(25).then(setAudit).catch(() => {});
  }, [authRequired]);

  return (
    <div className="flex-1 min-w-0">
      <TopBar title="Settings" />
      <div className="p-6 space-y-4">
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
          <Card title="Risk Thresholds">
            <div className="p-5 space-y-4">
              {[['Low → Medium', 40, '#F5C04E'], ['Medium → Critical', 70, '#F0436E']].map(([name, val, c]) => (
                <div key={name}>
                  <div className="flex items-center justify-between text-2xs mb-1.5">
                    <span className="text-bone-dim">{name}</span>
                    <span className="font-mono tabular-nums" style={{ color: c }}>{val}</span>
                  </div>
                  <div className="h-1.5 bg-ink-800 rounded-full">
                    <div className="h-full rounded-full" style={{ width: `${val}%`, background: c }} />
                  </div>
                </div>
              ))}
            </div>
          </Card>

          <Card title="Alert Routing">
            <div className="divide-y divide-ink-700/50">
              {ROUTING.map((r) => (
                <div key={r.sev} className="px-5 py-3 flex items-center justify-between">
                  <span className="text-xs font-medium" style={{ color: r.color }}>{r.sev}</span>
                  <span className="text-xs text-bone-dim font-mono">{r.channel}</span>
                </div>
              ))}
            </div>
          </Card>

          <Card title="Factor Weights" className="lg:col-span-2">
            <div className="p-5">
              <p className="text-xs text-bone-dim mb-4 max-w-2xl">
                Each tenant can override default factor weights. The engine recomputes scores within 60 seconds of a change.
              </p>
              <div className="grid grid-cols-2 md:grid-cols-4 gap-3">
                {WEIGHTS.map(([name, w]) => (
                  <div key={name} className="border border-ink-700 rounded p-3">
                    <div className="label mb-1.5">{name}</div>
                    <div className="text-base font-mono tabular-nums text-bone">{w.toFixed(2)}</div>
                  </div>
                ))}
              </div>
            </div>
          </Card>
        </div>

        {authRequired && (
          <Card title="Audit Trail" action={<span className="text-2xs text-bone-muted">recent security events</span>}>
            {audit.length === 0 ? (
              <div className="p-5 text-xs text-bone-muted">No recent events.</div>
            ) : (
              <div className="divide-y divide-ink-700/50">
                {audit.map((e, i) => (
                  <div key={i} className="px-4 py-2.5 flex items-center justify-between text-xs">
                    <div className="flex items-center gap-3 min-w-0">
                      <span className={`pill ${e.outcome === 'SUCCESS' ? 'bg-sev-low/15 text-sev-low' : 'bg-sev-critical/15 text-sev-critical'}`}>
                        {e.outcome}
                      </span>
                      <span className="font-mono text-bone">{e.action}</span>
                      {e.target && <span className="text-bone-dim truncate">{e.target}</span>}
                    </div>
                    <div className="flex items-center gap-3 text-2xs text-bone-muted shrink-0">
                      {e.ipAddress && <span className="font-mono">{e.ipAddress}</span>}
                      <span>{e.createdAt ? new Date(e.createdAt).toLocaleString() : ''}</span>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </Card>
        )}
      </div>
    </div>
  );
}
