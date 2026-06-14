import { useEffect, useState } from 'react';
import { Github, MessageSquare, AlertCircle, Layers } from 'lucide-react';
import TopBar from '../components/TopBar.jsx';
import Card from '../components/Card.jsx';
import { api } from '../lib/api.js';

const SOURCES = [
  { id: 'github', name: 'GitHub', icon: Github, extracts: ['PR open/merge times', 'Review depth', 'Commit velocity', 'After-hours commits', 'PR churn'] },
  { id: 'jira', name: 'Jira', icon: Layers, extracts: ['Ticket reopen rate', 'Sprint velocity delta', 'Bug-to-feature ratio', 'Blocked > 48h', 'WIP age'] },
  { id: 'pagerduty', name: 'PagerDuty', icon: AlertCircle, extracts: ['Incident frequency', 'MTTR', 'On-call load', 'Repeat incidents', 'Ack-not-resolved age'] },
  { id: 'slack', name: 'Slack', icon: MessageSquare, extracts: ['Channel sentiment', 'After-hours volume', 'Thread depth', 'Cross-team escalations', 'Question-to-answer ratio'] },
];

export default function Signals() {
  const [summary, setSummary] = useState(null);
  useEffect(() => { api.fleetSummary().then(setSummary).catch(() => {}); }, []);

  // Rough per-source share for display
  const total = summary?.signalsIngestedToday || 0;
  const shares = { github: 0.57, jira: 0.26, pagerduty: 0.01, slack: 0.16 };

  return (
    <div className="flex-1 min-w-0">
      <TopBar title="Signals" />
      <div className="p-6 space-y-4">
        <p className="text-xs text-bone-dim max-w-2xl">
          Signals are ingested from existing tools via webhooks — no agents, no SDK. One OAuth handshake per
          integration and the signal pipeline starts within minutes.
        </p>
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
          {SOURCES.map((src) => {
            const Icon = src.icon;
            const count = Math.round(total * (shares[src.id] || 0));
            return (
              <Card key={src.id}>
                <div className="p-5">
                  <div className="flex items-center justify-between mb-4">
                    <div className="flex items-center gap-3">
                      <div className="w-9 h-9 rounded-lg border border-ink-700 bg-ink-850 grid place-items-center">
                        <Icon size={17} className="text-accent" strokeWidth={1.75} />
                      </div>
                      <div>
                        <div className="text-sm font-semibold text-bone">{src.name}</div>
                        <div className="flex items-center gap-1.5 mt-0.5">
                          <span className="w-1.5 h-1.5 rounded-full bg-sev-low" />
                          <span className="text-2xs text-bone-muted">Connected</span>
                        </div>
                      </div>
                    </div>
                    <div className="text-right">
                      <div className="text-sm font-mono tabular-nums text-bone">{count.toLocaleString()}</div>
                      <div className="text-2xs text-bone-muted">events / 24h</div>
                    </div>
                  </div>
                  <div className="border-t border-ink-700 pt-3">
                    <div className="label mb-2">Extracted signals</div>
                    <div className="flex flex-wrap gap-1.5">
                      {src.extracts.map((e) => (
                        <span key={e} className="text-2xs px-2 py-1 rounded bg-ink-800 text-bone-dim">{e}</span>
                      ))}
                    </div>
                  </div>
                </div>
              </Card>
            );
          })}
        </div>
      </div>
    </div>
  );
}
