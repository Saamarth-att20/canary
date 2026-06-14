import { useEffect, useState } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { ArrowLeft, AlertTriangle, CheckCircle, Info, GitCommit } from 'lucide-react';
import {
  AreaChart, Area, BarChart, Bar, ResponsiveContainer, XAxis, YAxis, Tooltip, CartesianGrid, ReferenceLine,
} from 'recharts';
import TopBar from '../components/TopBar.jsx';
import Card from '../components/Card.jsx';
import FactorBars from '../components/FactorBars.jsx';
import { api, analysis as analysisApi } from '../lib/api.js';
import { bandColor, bandLabel, pillClass, relativeTime } from '../lib/format.js';

export default function ServiceDetail() {
  const { id } = useParams();
  const navigate = useNavigate();
  const [service, setService] = useState(null);
  const [insight, setInsight] = useState(null);
  const [insightLoading, setInsightLoading] = useState(false);

  useEffect(() => {
    let mounted = true;
    api.service(id).then((s) => mounted && setService(s)).catch(() => {});
    return () => { mounted = false; };
  }, [id]);

  useEffect(() => {
    if (!id) return;
    setInsightLoading(true);
    analysisApi.forService(id)
      .then((r) => { setInsight(r); setInsightLoading(false); })
      .catch(() => setInsightLoading(false));
  }, [id]);

  if (!service) {
    return (
      <div className="flex-1">
        <TopBar title="Service" />
        <div className="p-6 text-xs text-bone-muted">Loading…</div>
      </div>
    );
  }

  const color = bandColor(service.band);

  return (
    <div className="flex-1 min-w-0">
      <TopBar title={service.name}>
        <button onClick={() => navigate('/services')} className="ml-2 text-bone-muted hover:text-bone">
          <ArrowLeft size={15} />
        </button>
      </TopBar>

      <div className="p-6 space-y-5">
        {/* Header strip */}
        <div className="flex flex-wrap items-center gap-x-8 gap-y-3">
          <div>
            <div className="label mb-1">Risk Score</div>
            <div className="flex items-center gap-3">
              <span className="text-3xl font-semibold tabular-nums" style={{ color }}>{service.score}</span>
              <span className={`pill ${pillClass(service.band)}`}>{bandLabel(service.band)}</span>
            </div>
          </div>
          <div>
            <div className="label mb-1">Team</div>
            <div className="text-sm text-bone">{service.team}</div>
          </div>
          <div>
            <div className="label mb-1">7d Delta</div>
            <div className="text-sm font-mono tabular-nums" style={{ color: service.delta > 0 ? '#F0436E' : '#4FB286' }}>
              {service.delta >= 0 ? '+' : ''}{service.delta}
            </div>
          </div>
          <div>
            <div className="label mb-1">Predicted 72h</div>
            <div className="text-sm font-mono tabular-nums text-bone">{Math.min(95, service.score + 5)}%</div>
          </div>
          <div>
            <div className="label mb-1">Updated</div>
            <div className="text-sm text-bone-dim">{relativeTime(service.lastUpdated)}</div>
          </div>
        </div>

        <div className="grid grid-cols-12 gap-4">
          {/* 30d trend */}
          <Card title="Risk Score · 30 Days" className="col-span-12 lg:col-span-8">
            <div className="px-2 py-3" style={{ height: 260 }}>
              <ResponsiveContainer width="100%" height="100%">
                <AreaChart data={service.trend} margin={{ top: 8, right: 16, left: 0, bottom: 0 }}>
                  <defs>
                    <linearGradient id="rf" x1="0" y1="0" x2="0" y2="1">
                      <stop offset="0%" stopColor={color} stopOpacity={0.3} />
                      <stop offset="100%" stopColor={color} stopOpacity={0} />
                    </linearGradient>
                  </defs>
                  <CartesianGrid strokeDasharray="3 3" />
                  <XAxis dataKey="date" tickFormatter={(d) => d.slice(5)} interval={4} axisLine={false} tickLine={false} />
                  <YAxis domain={[0, 100]} ticks={[0, 40, 70, 100]} axisLine={false} tickLine={false} width={28} />
                  <ReferenceLine y={70} stroke="#F0436E" strokeDasharray="2 4" strokeOpacity={0.4} />
                  <ReferenceLine y={40} stroke="#F5C04E" strokeDasharray="2 4" strokeOpacity={0.4} />
                  <Tooltip
                    cursor={{ stroke: color, strokeWidth: 1, strokeDasharray: '2 2' }}
                    content={({ active, payload, label }) => {
                      if (!active || !payload?.length) return null;
                      return (
                        <div className="card px-3 py-2 text-2xs font-mono">
                          <div className="text-bone-muted">{label}</div>
                          <div style={{ color }} className="tabular-nums mt-1">risk · {payload[0].value}</div>
                        </div>
                      );
                    }}
                  />
                  <Area type="monotone" dataKey="risk" stroke={color} strokeWidth={1.8} fill="url(#rf)" />
                </AreaChart>
              </ResponsiveContainer>
            </div>
          </Card>

          {/* Hourly activity */}
          <Card title="Activity · 24h" className="col-span-12 lg:col-span-4">
            <div className="px-2 py-3" style={{ height: 260 }}>
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={service.hourly} margin={{ top: 8, right: 12, left: 0, bottom: 0 }}>
                  <CartesianGrid strokeDasharray="3 3" />
                  <XAxis dataKey="hour" axisLine={false} tickLine={false} interval={5} />
                  <YAxis axisLine={false} tickLine={false} width={24} />
                  <Tooltip cursor={{ fill: 'rgba(91,141,239,0.08)' }}
                    content={({ active, payload, label }) => {
                      if (!active || !payload?.length) return null;
                      return (
                        <div className="card px-3 py-2 text-2xs font-mono">
                          <div className="text-bone-muted mb-1">{String(label).padStart(2, '0')}:00</div>
                          {payload.map((p) => (
                            <div key={p.dataKey} className="flex items-center gap-2 text-bone">
                              <span className="w-1.5 h-1.5" style={{ background: p.color }} />
                              <span className="text-bone-dim">{p.dataKey}</span>
                              <span className="ml-auto tabular-nums">{p.value}</span>
                            </div>
                          ))}
                        </div>
                      );
                    }}
                  />
                  <Bar dataKey="commits" stackId="a" fill="#5B8DEF" />
                  <Bar dataKey="prs" stackId="a" fill="#8AB0F5" />
                  <Bar dataKey="reviews" stackId="a" fill="#F5C04E" />
                </BarChart>
              </ResponsiveContainer>
            </div>
          </Card>

          {/* Factor breakdown */}
          <Card title="Risk Factors" action={<span className="text-2xs text-bone-muted">weighted z-scores</span>} className="col-span-12">
            <FactorBars factors={service.factors} />
          </Card>

          {/* Commit-level risk analysis */}
          <div className="col-span-12">
            <InsightPanel insight={insight} loading={insightLoading} />
          </div>
        </div>
      </div>
    </div>
  );
}

const SEV_COLORS = { HIGH: '#EF4444', MEDIUM: '#F5C04E', LOW: '#64748b' };
const SEV_ICONS  = {
  HIGH:   <AlertTriangle size={13} className="text-red-400 shrink-0 mt-0.5" />,
  MEDIUM: <AlertTriangle size={13} className="text-yellow-400 shrink-0 mt-0.5" />,
  LOW:    <Info size={13} className="text-bone-muted shrink-0 mt-0.5" />,
};

function InsightPanel({ insight, loading }) {
  if (loading) {
    return (
      <div className="rounded-lg border border-ink-700/60 bg-ink-900/40 p-5 text-xs text-bone-muted animate-pulse">
        Analyzing commits for risk…
      </div>
    );
  }
  if (!insight) return null;

  return (
    <div className="rounded-lg border border-ink-700/60 bg-ink-900/40 overflow-hidden">
      {/* Header */}
      <div className="flex items-center gap-2 px-5 py-3 border-b border-ink-700/60">
        <GitCommit size={14} className="text-accent" />
        <span className="text-xs font-semibold text-bone">Commit Risk Analysis</span>
        {insight.analysisAvailable
          ? <span className="ml-auto pill bg-sev-low/15 text-sev-low text-2xs">AI-powered</span>
          : <span className="ml-auto pill bg-ink-700 text-bone-muted text-2xs">Behavioral only</span>}
      </div>

      {/* Summary */}
      {insight.summary && (
        <div className="px-5 py-3 text-xs text-bone-dim border-b border-ink-700/40">
          {insight.summary}
        </div>
      )}

      {/* Findings */}
      {insight.findings && insight.findings.length > 0 ? (
        <div className="divide-y divide-ink-700/40">
          {insight.findings.map((f, i) => (
            <div key={i} className="px-5 py-4 space-y-2">
              {/* Commit header */}
              <div className="flex items-center gap-2 flex-wrap">
                <span className="font-mono text-2xs px-1.5 py-0.5 rounded bg-ink-700 text-accent">
                  {f.shortSha || f.sha?.substring(0,8)}
                </span>
                <span className="text-2xs text-bone-muted">{f.author}</span>
                <span className="text-2xs text-bone truncate flex-1">{f.message}</span>
                <span className="text-2xs font-medium shrink-0" style={{ color: SEV_COLORS[f.severity] }}>
                  {f.severity}
                </span>
              </div>

              {/* File + line */}
              <div className="flex items-start gap-2">
                {SEV_ICONS[f.severity] || SEV_ICONS.MEDIUM}
                <div className="space-y-1 min-w-0">
                  <div className="font-mono text-2xs text-accent">
                    {f.file}{f.lineNumber > 0 ? `:${f.lineNumber}` : ''}
                  </div>
                  <div className="text-xs text-bone-dim">{f.riskReason}</div>
                </div>
              </div>

              {/* Suggested fix */}
              {f.suggestedFix && (
                <div className="flex items-start gap-2 ml-5">
                  <CheckCircle size={12} className="text-sev-low shrink-0 mt-0.5" />
                  <div className="text-xs text-sev-low">{f.suggestedFix}</div>
                </div>
              )}
            </div>
          ))}
        </div>
      ) : (
        insight.analysisAvailable && (
          <div className="px-5 py-4 text-xs text-bone-muted flex items-center gap-2">
            <CheckCircle size={13} className="text-sev-low" />
            No specific line-level risks found in recent commits.
          </div>
        )
      )}
    </div>
  );
}
