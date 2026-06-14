import { useEffect, useState } from 'react';
import {
  Area, AreaChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis,
} from 'recharts';
import { ShieldAlert, Workflow, Clock, PlugZap } from 'lucide-react';
import TopBar from '../components/TopBar.jsx';
import Card from '../components/Card.jsx';
import StatTile from '../components/StatTile.jsx';
import { soc } from '../lib/api.js';

const severityClass = {
  CRITICAL: 'text-sev-critical bg-sev-critical/10 border-sev-critical/30',
  HIGH: 'text-sev-high bg-sev-high/10 border-sev-high/30',
  MEDIUM: 'text-sev-medium bg-sev-medium/10 border-sev-medium/30',
};

export default function Overview() {
  const [summary, setSummary] = useState(null);
  const [alerts, setAlerts] = useState([]);
  const [tools, setTools] = useState([]);
  const [caseDetail, setCaseDetail] = useState(null);

  useEffect(() => {
    let mounted = true;
    function load() {
      Promise.all([soc.summary(), soc.alerts(), soc.tools(), soc.caseDetail()])
        .then(([s, a, t, c]) => {
          if (!mounted) return;
          setSummary(s); setAlerts(a); setTools(t); setCaseDetail(c);
        })
        .catch(() => {});
    }
    load();
    const id = setInterval(load, 10000);
    return () => { mounted = false; clearInterval(id); };
  }, []);

  if (!summary) {
    return (
      <div className="flex-1">
        <TopBar title="SOC Command" subtitle="AI triage, evidence correlation, and approved response across security tools" />
        <div className="p-6 text-xs text-bone-muted">Loading SOC workspace...</div>
      </div>
    );
  }

  return (
    <div className="flex-1 min-w-0">
      <TopBar title="SOC Command" subtitle="Blank workspace until you connect real security systems" />
      <div className="p-6 space-y-5">
        <div className="grid grid-cols-1 md:grid-cols-5 gap-4">
          <StatTile label="Open Alerts" value={summary.openAlerts} sub="Across SIEM, EDR, MDR" accent="#F0436E" to="/alerts" />
          <StatTile label="Critical Cases" value={summary.criticalCases} sub="Need analyst decision" accent="#FF8A3D" to="/alerts" />
          <StatTile label="Pending Approvals" value={summary.pendingApprovals} sub="Action gated" accent="#F5C04E" to="/alerts" />
          <StatTile label="Actions Run" value={summary.automatedActions} sub="Dry-run workflow log" accent="#4FB286" to="/alerts" />
          <StatTile label="Tools Online" value={summary.toolsConnected} sub="SOC + IAM connectors" accent="#5B8DEF" to="/integrations" />
        </div>

        <div className="grid grid-cols-12 gap-4">
          <Card title="Real-Time Alert Intake" className="col-span-12 lg:col-span-7">
            <div className="px-2 py-3" style={{ height: 230 }}>
              {summary.timeline.length === 0 ? (
                <EmptyState
                  title="No real-time intake yet"
                  body="Connect a SIEM, EDR, MDR, IAM, SOAR, or MCP system to start receiving live alerts and cases."
                  action="Go to Connect"
                  href="/integrations"
                />
              ) : (
                <ResponsiveContainer width="100%" height="100%">
                  <AreaChart data={summary.timeline} margin={{ top: 10, right: 16, left: 0, bottom: 0 }}>
                    <defs>
                      <linearGradient id="alerts" x1="0" y1="0" x2="0" y2="1">
                        <stop offset="0%" stopColor="#F0436E" stopOpacity={0.28} />
                        <stop offset="100%" stopColor="#F0436E" stopOpacity={0} />
                      </linearGradient>
                      <linearGradient id="actions" x1="0" y1="0" x2="0" y2="1">
                        <stop offset="0%" stopColor="#4FB286" stopOpacity={0.24} />
                        <stop offset="100%" stopColor="#4FB286" stopOpacity={0} />
                      </linearGradient>
                    </defs>
                    <CartesianGrid strokeDasharray="3 3" />
                    <XAxis dataKey="time" axisLine={false} tickLine={false} />
                    <YAxis axisLine={false} tickLine={false} width={28} />
                    <Tooltip contentStyle={{ background: '#11151E', border: '1px solid #252C3B', borderRadius: 6 }} />
                    <Area dataKey="alerts" stroke="#F0436E" fill="url(#alerts)" strokeWidth={1.8} />
                    <Area dataKey="cases" stroke="#5B8DEF" fill="none" strokeWidth={1.6} />
                    <Area dataKey="actions" stroke="#4FB286" fill="url(#actions)" strokeWidth={1.6} />
                  </AreaChart>
                </ResponsiveContainer>
              )}
            </div>
          </Card>

          <Card title="Connected Control Plane" className="col-span-12 lg:col-span-5">
            <div className="p-4 grid grid-cols-1 sm:grid-cols-2 gap-3">
              {tools.length === 0 ? (
                <div className="sm:col-span-2">
                  <EmptyState
                    title="No systems added"
                    body="Add your own Splunk, CrowdStrike, Torq, ReliaQuest, IAM, MCP, or custom service connection."
                    action="Add system"
                    href="/integrations"
                  />
                </div>
              ) : tools.map((tool) => (
                <div key={tool.id} className="border border-ink-700 rounded bg-ink-900 p-3">
                  <div className="flex items-center justify-between gap-2">
                    <div className="text-xs font-semibold text-bone">{tool.name}</div>
                    <span className="w-2 h-2 rounded-full bg-sev-medium" />
                  </div>
                  <div className="text-2xs text-bone-muted mt-1">{tool.category}</div>
                  <div className="text-2xs text-bone-dim mt-2">{tool.lastSync}</div>
                </div>
              ))}
            </div>
          </Card>
        </div>

        <div className="grid grid-cols-12 gap-4">
          <Card title="AI Triage Queue" className="col-span-12 lg:col-span-6">
            <div className="divide-y divide-ink-700">
              {alerts.length === 0 ? (
                <div className="p-4">
                  <EmptyState
                    title="No alerts or cases"
                    body="The triage queue stays empty until a connected system sends real alerts, cases, or tickets."
                  />
                </div>
              ) : alerts.map((alert) => (
                <a key={alert.id} href="/alerts" className="block p-4 hover:bg-ink-850 transition-colors">
                  <div className="flex items-start justify-between gap-3">
                    <div>
                      <div className="text-sm font-semibold text-bone">{alert.title}</div>
                      <div className="text-2xs text-bone-muted mt-1">{alert.entity} · {alert.source} · confidence {alert.confidence}%</div>
                    </div>
                    <span className={`text-2xs border rounded px-2 py-1 ${severityClass[alert.severity] || severityClass.MEDIUM}`}>
                      {alert.severity}
                    </span>
                  </div>
                  <div className="mt-3 text-xs text-bone-dim">{alert.recommendedAction}</div>
                </a>
              ))}
            </div>
          </Card>

          <Card title="Claude MCP Investigation" className="col-span-12 lg:col-span-6">
            {!caseDetail ? (
              <div className="p-4">
                <EmptyState
                  title="No investigation selected"
                  body="Once real alerts arrive, Claude MCP analysis, evidence, blast radius, and approval questions will appear here."
                />
              </div>
            ) : (
              <div className="p-4 space-y-4">
                <div className="text-sm text-bone leading-relaxed">{caseDetail.analystSummary}</div>
                <div className="grid grid-cols-2 gap-3">
                  <Signal icon={ShieldAlert} label="Blast radius" value={caseDetail.blastRadius} />
                  <Signal icon={Clock} label="Mean triage" value={`${summary.meanTriageMinutes} minutes`} />
                  <Signal icon={Workflow} label="Decision model" value="Human-approved high-risk actions" />
                  <Signal icon={PlugZap} label="Execution" value="Torq workflows and tool APIs" />
                </div>
                <div className="border-t border-ink-700 pt-3">
                  <div className="text-xs font-semibold text-bone mb-2">Next decisions</div>
                  <div className="space-y-2">
                    {caseDetail.questionsForHuman.map((q) => (
                      <div key={q} className="text-xs text-bone-dim bg-ink-850 border border-ink-700 rounded px-3 py-2">{q}</div>
                    ))}
                  </div>
                </div>
              </div>
            )}
          </Card>
        </div>
      </div>
    </div>
  );
}

function Signal({ icon: Icon, label, value }) {
  return (
    <div className="border border-ink-700 rounded bg-ink-850 p-3">
      <div className="flex items-center gap-2 text-2xs text-bone-muted uppercase">
        <Icon size={13} />
        {label}
      </div>
      <div className="text-xs text-bone mt-2 leading-relaxed">{value}</div>
    </div>
  );
}

function EmptyState({ title, body, action, href }) {
  return (
    <div className="h-full min-h-[160px] grid place-items-center text-center px-4">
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
