import { useEffect, useState } from 'react';
import { Check, X, ShieldAlert, TerminalSquare, UserX, Workflow } from 'lucide-react';
import TopBar from '../components/TopBar.jsx';
import Card from '../components/Card.jsx';
import { soc } from '../lib/api.js';

const severityClass = {
  CRITICAL: 'text-sev-critical bg-sev-critical/10 border-sev-critical/30',
  HIGH: 'text-sev-high bg-sev-high/10 border-sev-high/30',
  MEDIUM: 'text-sev-medium bg-sev-medium/10 border-sev-medium/30',
};

const actionIcons = {
  CrowdStrike: ShieldAlert,
  IAM: UserX,
  Torq: Workflow,
  ReliaQuest: TerminalSquare,
};

export default function Alerts() {
  const [alerts, setAlerts] = useState([]);
  const [caseDetail, setCaseDetail] = useState(null);
  const [selectedAlertId, setSelectedAlertId] = useState(null);
  const [result, setResult] = useState(null);
  const [busy, setBusy] = useState('');

  async function load(nextSelectedId = selectedAlertId) {
    const a = await soc.alerts();
    const id = nextSelectedId || a[0]?.id || null;
    const c = id ? await soc.caseDetail(id) : null;
    setAlerts(a);
    setSelectedAlertId(id);
    setCaseDetail(c);
  }

  useEffect(() => {
    load().catch(() => {});
    const id = setInterval(() => load().catch(() => {}), 10000);
    return () => clearInterval(id);
  }, []);

  async function decide(actionId, decision) {
    setBusy(`${actionId}:${decision}`);
    try {
      const res = await soc.decide(actionId, decision, 'Approved from Canary SOC prototype');
      setResult(res);
      await load();
    } finally {
      setBusy('');
    }
  }

  return (
    <div className="flex-1 min-w-0">
      <TopBar title="AI Triage" subtitle="No triage data appears until connected systems send real alerts or cases" />
      <div className="p-6 grid grid-cols-12 gap-4">
        <Card title="New Alerts, Cases, Tickets" className="col-span-12 lg:col-span-4">
          <div className="divide-y divide-ink-700">
            {alerts.length === 0 ? (
              <EmptyState
                title="No alerts yet"
                body="Connect a real system first. Incoming alerts, cases, and tickets will show here after ingestion is wired."
                action="Open Connect"
                href="/integrations"
              />
            ) : alerts.map((alert) => (
              <button
                key={alert.id}
                type="button"
                onClick={() => load(alert.id)}
                className={`w-full text-left p-4 transition-colors hover:bg-ink-850 ${
                  selectedAlertId === alert.id ? 'bg-accent/10' : ''
                }`}
              >
                <div className="flex items-start justify-between gap-3">
                  <div>
                    <div className="text-sm font-semibold text-bone">{alert.title}</div>
                    <div className="text-2xs text-bone-muted mt-1">{alert.source} · {alert.entityType}</div>
                  </div>
                  <span className={`text-2xs border rounded px-2 py-1 ${severityClass[alert.severity] || severityClass.MEDIUM}`}>
                    {alert.severity}
                  </span>
                </div>
                <div className="mt-3 text-xs text-bone-dim">{alert.entity}</div>
                <div className="mt-2 flex flex-wrap gap-1.5">
                  {alert.correlatedTools.map((tool) => (
                    <span key={tool} className="text-2xs text-bone-muted border border-ink-700 rounded px-2 py-1">{tool}</span>
                  ))}
                </div>
              </button>
            ))}
          </div>
        </Card>

        <div className="col-span-12 lg:col-span-8 space-y-4">
          <Card title={caseDetail ? `Case ${caseDetail.id} · Claude Investigation` : 'Claude Investigation'}>
            {!caseDetail ? (
              <EmptyState
                title="No case selected"
                body="Claude investigation details stay blank until there is a real alert or case to analyze."
              />
            ) : (
              <div className="p-4 space-y-4">
                <div>
                  <div className="text-sm font-semibold text-bone mb-2">{caseDetail.alert.title}</div>
                  <p className="text-sm text-bone-dim leading-relaxed">{caseDetail.analystSummary}</p>
                </div>

                <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
                  {caseDetail.evidence.map((item) => (
                    <div key={`${item.tool}-${item.label}`} className="border border-ink-700 rounded bg-ink-850 p-3">
                      <div className="flex items-center justify-between gap-2">
                        <div className="text-xs font-semibold text-bone">{item.tool}</div>
                        <div className="text-2xs text-bone-muted">{item.observedAt}</div>
                      </div>
                      <div className="text-2xs text-accent mt-2">{item.label}</div>
                      <div className="text-xs text-bone-dim mt-1 leading-relaxed">{item.detail}</div>
                    </div>
                  ))}
                </div>

                <div className="border-t border-ink-700 pt-4">
                  <div className="text-xs font-semibold text-bone mb-2">Blast radius</div>
                  <div className="text-xs text-bone-dim leading-relaxed bg-ink-850 border border-ink-700 rounded p-3">
                    {caseDetail.blastRadius}
                  </div>
                </div>
              </div>
            )}
          </Card>

          <Card title="Approval-Gated Response Plan">
            {!caseDetail ? (
              <EmptyState
                title="No pending response plan"
                body="Approval buttons will appear only after a real case produces recommended actions."
              />
            ) : (
              <div className="divide-y divide-ink-700">
                {caseDetail.plan.map((action) => {
                  const Icon = actionIcons[action.tool] || Workflow;
                  const needsApproval = action.status === 'APPROVAL_REQUIRED';
                  return (
                    <div key={action.id} className="p-4 flex flex-col md:flex-row md:items-center gap-4 justify-between">
                      <div className="flex items-start gap-3">
                        <div className="w-9 h-9 rounded border border-ink-700 bg-ink-850 grid place-items-center text-accent">
                          <Icon size={17} />
                        </div>
                        <div>
                          <div className="text-sm font-semibold text-bone">{action.label}</div>
                          <div className="text-2xs text-bone-muted mt-1">{action.tool} · {action.mode} · risk {action.risk}</div>
                          <div className="text-xs text-bone-dim mt-2">{action.detail}</div>
                          <div className="text-2xs text-accent mt-2">Status: {action.status}</div>
                        </div>
                      </div>
                      <div className="flex items-center gap-2 shrink-0">
                        <button
                          onClick={() => decide(action.id, 'approve')}
                          disabled={!needsApproval || busy}
                          className="w-9 h-9 grid place-items-center rounded bg-sev-low/15 text-sev-low border border-sev-low/30 disabled:opacity-40"
                          title="Approve action"
                        >
                          <Check size={15} />
                        </button>
                        <button
                          onClick={() => decide(action.id, 'reject')}
                          disabled={!needsApproval || busy}
                          className="w-9 h-9 grid place-items-center rounded bg-sev-critical/10 text-sev-critical border border-sev-critical/30 disabled:opacity-40"
                          title="Reject action"
                        >
                          <X size={15} />
                        </button>
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </Card>

          {result && (
            <div className="border border-sev-low/30 bg-sev-low/10 text-sev-low rounded px-4 py-3 text-xs">
              {result.message} This prototype records a dry-run tool result instead of touching production systems.
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

function EmptyState({ title, body, action, href }) {
  return (
    <div className="min-h-[180px] grid place-items-center text-center p-6">
      <div>
        <div className="text-sm font-semibold text-bone">{title}</div>
        <div className="text-xs text-bone-muted mt-2 max-w-md">{body}</div>
        {action && href && (
          <a href={href} className="inline-flex mt-4 text-xs text-accent hover:text-accent-hover">
            {action}
          </a>
        )}
      </div>
    </div>
  );
}
