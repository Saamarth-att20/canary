import { useEffect, useMemo, useState } from 'react';
import {
  Activity, Bot, KeyRound, Plus, Save, Shield, Trash2, Workflow, Database, RadioTower, PlayCircle, RefreshCw,
} from 'lucide-react';
import TopBar from '../components/TopBar.jsx';
import Card from '../components/Card.jsx';
import { soc } from '../lib/api.js';

const TEMPLATES = {
  SPLUNK: {
    label: 'Splunk',
    category: 'SIEM',
    icon: Database,
    placeholderUrl: 'https://splunk.company.com:8089',
    queryLabel: 'SPL / saved search',
    queryPlaceholder: 'index=security earliest=-5m | table _time, host, user, severity, message',
    capabilities: ['Search logs', 'Pull alerts', 'Build timeline', 'Correlate detections'],
  },
  CROWDSTRIKE: {
    label: 'CrowdStrike',
    category: 'EDR',
    icon: Shield,
    placeholderUrl: 'https://api.crowdstrike.com',
    queryLabel: 'Detection filter',
    queryPlaceholder: 'status:new+severity:high',
    capabilities: ['Read detections', 'Get host context', 'Contain host', 'Collect RTR evidence'],
  },
  RELIAQUEST: {
    label: 'ReliaQuest',
    category: 'MDR / Case Management',
    icon: RadioTower,
    placeholderUrl: 'https://api.reliaquest.example',
    queryLabel: 'Case queue/filter',
    queryPlaceholder: 'status=open severity>=medium',
    capabilities: ['Read cases', 'Update disposition', 'Attach AI summary', 'Escalate case'],
  },
  TORQ: {
    label: 'Torq',
    category: 'SOAR',
    icon: Workflow,
    placeholderUrl: 'https://api.torq.io',
    queryLabel: 'Workflow trigger',
    queryPlaceholder: 'compromised_user_response',
    capabilities: ['Run approved workflows', 'Notify SOC', 'Open bridge', 'Coordinate remediation'],
  },
  IAM: {
    label: 'Okta / Entra IAM',
    category: 'IAM',
    icon: KeyRound,
    placeholderUrl: 'https://your-tenant.okta.com or https://graph.microsoft.com',
    queryLabel: 'Identity scope',
    queryPlaceholder: 'users, sessions, risky sign-ins',
    capabilities: ['Read sign-ins', 'Revoke sessions', 'Force password reset', 'Disable risky user'],
  },
  CLAUDE_MCP: {
    label: 'Claude MCP',
    category: 'AI Tool Layer',
    icon: Bot,
    placeholderUrl: 'http://localhost:3000/mcp',
    queryLabel: 'MCP server/tools',
    queryPlaceholder: 'soc-tools, splunk-search, torq-actions',
    capabilities: ['Investigate alerts', 'Call approved tools', 'Draft response plans', 'Summarize evidence'],
  },
  GITHUB: {
    label: 'GitHub',
    category: 'Code / Audit',
    icon: Activity,
    placeholderUrl: 'https://api.github.com',
    queryLabel: 'Org/repo scope',
    queryPlaceholder: 'my-org/* or my-org/security-repo',
    capabilities: ['Read audit events', 'Read Dependabot alerts', 'Read code scanning alerts', 'Open issues'],
  },
  CUSTOM: {
    label: 'Custom',
    category: 'Custom',
    icon: Activity,
    placeholderUrl: 'https://api.vendor.com',
    queryLabel: 'Query/filter',
    queryPlaceholder: 'status=open severity=high',
    capabilities: ['Read alerts'],
  },
};

export default function Integrations() {
  const [tools, setTools] = useState([]);
  const [selected, setSelected] = useState(null);
  const [showForm, setShowForm] = useState(false);
  const [template, setTemplate] = useState('SPLUNK');
  const [name, setName] = useState(TEMPLATES.SPLUNK.label);
  const [baseUrl, setBaseUrl] = useState('');
  const [apiToken, setApiToken] = useState('');
  const [query, setQuery] = useState('');
  const [pollingIntervalSeconds, setPollingIntervalSeconds] = useState(300);
  const [capabilities, setCapabilities] = useState(TEMPLATES.SPLUNK.capabilities.join(', '));
  const [message, setMessage] = useState('');

  const current = TEMPLATES[template];
  const Icon = current.icon;

  async function refresh(selectId) {
    const list = await soc.tools();
    setTools(list);
    if (selectId) setSelected(list.find((tool) => tool.id === selectId) || null);
    else if (selected) setSelected(list.find((tool) => tool.id === selected.id) || null);
    else setSelected(list[0] || null);
  }

  useEffect(() => { refresh().catch(() => {}); }, []);

  function chooseTemplate(next) {
    const t = TEMPLATES[next];
    setTemplate(next);
    setName(t.label);
    setBaseUrl('');
    setApiToken('');
    setQuery('');
    setCapabilities(t.capabilities.join(', '));
    setMessage('');
  }

  async function addSystem(e) {
    e.preventDefault();
    setMessage('');
    const created = await soc.addTool({
      name: name.trim(),
      type: template,
      category: current.category,
      baseUrl: baseUrl.trim(),
      apiToken,
      query: query.trim(),
      pollingIntervalSeconds: Number(pollingIntervalSeconds),
      capabilities: capabilities.split(',').map((item) => item.trim()).filter(Boolean),
    });
    setShowForm(false);
    setApiToken('');
    setMessage(`${created.name} saved. Token is stored server-side and not returned to the browser.`);
    await refresh(created.id);
  }

  async function testSelected() {
    if (!selected) return;
    const result = await soc.testTool(selected.id);
    setMessage(result.message);
    await refresh(selected.id);
  }

  async function syncSelected() {
    if (!selected) return;
    const result = await soc.syncTool(selected.id);
    setMessage(result.message);
    await refresh(selected.id);
  }

  async function removeSystem(id) {
    await soc.deleteTool(id);
    setSelected(null);
    setMessage('System removed.');
    await refresh();
  }

  return (
    <div className="flex-1 min-w-0">
      <TopBar title="Connect" subtitle="Configure credentials for SIEM, EDR, MDR, SOAR, IAM, MCP, and code security tools" />
      <div className="p-6 grid grid-cols-12 gap-4">
        <Card
          title="Systems"
          action={(
            <button
              onClick={() => setShowForm((open) => !open)}
              className="inline-flex items-center gap-1.5 text-2xs text-accent hover:text-accent-hover"
            >
              <Plus size={13} /> Add system
            </button>
          )}
          className="col-span-12 lg:col-span-5"
        >
          <div className="p-4 border-b border-ink-700">
            {showForm ? (
              <form onSubmit={addSystem} className="space-y-3">
                <Field label="Tool type">
                  <select
                    value={template}
                    onChange={(e) => chooseTemplate(e.target.value)}
                    className="w-full bg-ink-800 border border-ink-700 rounded px-3 py-2 text-xs text-bone focus:outline-none focus:border-accent"
                  >
                    {Object.entries(TEMPLATES).map(([key, item]) => <option key={key} value={key}>{item.label}</option>)}
                  </select>
                </Field>

                <div className="flex items-center gap-3 rounded border border-ink-700 bg-ink-850 p-3">
                  <div className="w-9 h-9 rounded border border-ink-700 grid place-items-center text-accent">
                    <Icon size={17} />
                  </div>
                  <div>
                    <div className="text-xs font-semibold text-bone">{current.label}</div>
                    <div className="text-2xs text-bone-muted">{current.category}</div>
                  </div>
                </div>

                <Field label="Display name">
                  <input value={name} onChange={(e) => setName(e.target.value)} className="input" required />
                </Field>
                <Field label="Tenant / API base URL">
                  <input value={baseUrl} onChange={(e) => setBaseUrl(e.target.value)} placeholder={current.placeholderUrl} className="input" />
                </Field>
                <Field label="API token / credential">
                  <input value={apiToken} onChange={(e) => setApiToken(e.target.value)} placeholder="Stored server-side; not displayed after save" type="password" className="input" />
                </Field>
                <Field label={current.queryLabel}>
                  <input value={query} onChange={(e) => setQuery(e.target.value)} placeholder={current.queryPlaceholder} className="input" />
                </Field>
                <Field label="Polling interval seconds">
                  <input value={pollingIntervalSeconds} onChange={(e) => setPollingIntervalSeconds(e.target.value)} type="number" min="30" className="input" />
                </Field>
                <Field label="Capabilities">
                  <input value={capabilities} onChange={(e) => setCapabilities(e.target.value)} className="input" />
                </Field>
                <button type="submit" className="inline-flex items-center gap-2 bg-accent hover:bg-accent-hover text-white text-xs font-medium rounded px-3 py-2 transition-colors">
                  <Save size={13} /> Save connector
                </button>
              </form>
            ) : (
              <div className="text-xs text-bone-muted">
                Add the real endpoint and credential for each system. Alerts will stay empty until ingestion/polling is enabled for that connector.
              </div>
            )}
          </div>

          <div className="divide-y divide-ink-700">
            {tools.length === 0 ? (
              <EmptyState title="No systems configured" body="Click Add system to configure Splunk, CrowdStrike, ReliaQuest, Torq, IAM, Claude MCP, GitHub, or a custom connector." />
            ) : tools.map((tool) => <ToolRow key={tool.id} tool={tool} active={selected?.id === tool.id} onClick={() => setSelected(tool)} />)}
          </div>
        </Card>

        <div className="col-span-12 lg:col-span-7 space-y-4">
          {message && (
            <div className="border border-accent/30 bg-accent/10 text-accent rounded px-4 py-3 text-xs">
              {message}
            </div>
          )}

          <Card title={selected ? `${selected.name} Connector` : 'Connector Details'}>
            {!selected ? (
              <EmptyState title="Select or add a connector" body="Saved connector details, credential status, polling scope, and allowed capabilities will show here." />
            ) : (
              <div className="p-4 space-y-4">
                <div className="grid grid-cols-1 md:grid-cols-3 gap-3">
                  <Info label="Status" value={selected.status} />
                  <Info label="Credential" value={selected.credentialConfigured ? 'Configured' : 'Missing'} />
                  <Info label="Polling" value={`${selected.pollingIntervalSeconds}s`} />
                </div>
                <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
                  <Info label="Type" value={selected.type} />
                  <Info label="Base URL" value={selected.baseUrl || 'Not set'} />
                  <Info label="Query / scope" value={selected.query || 'Not set'} />
                  <Info label="Last sync" value={selected.lastSync} />
                </div>

                <div>
                  <div className="text-xs font-semibold text-bone mb-2">Allowed capabilities</div>
                  <div className="grid grid-cols-1 md:grid-cols-2 gap-2">
                    {selected.capabilities.map((capability) => (
                      <div key={capability} className="text-xs text-bone-dim border border-ink-700 rounded bg-ink-850 px-3 py-2">
                        {capability}
                      </div>
                    ))}
                  </div>
                </div>

                <div className="flex flex-wrap gap-2">
                  <button onClick={testSelected} className="inline-flex items-center gap-2 text-xs text-accent hover:text-accent-hover border border-accent/30 rounded px-3 py-2">
                    <PlayCircle size={13} /> Test configuration
                  </button>
                  <button onClick={syncSelected} className="inline-flex items-center gap-2 text-xs text-sev-low hover:text-bone border border-sev-low/30 rounded px-3 py-2">
                    <RefreshCw size={13} /> Sync now
                  </button>
                  <button onClick={() => removeSystem(selected.id)} className="inline-flex items-center gap-2 text-xs text-sev-critical hover:text-sev-high border border-sev-critical/30 rounded px-3 py-2">
                    <Trash2 size={13} /> Remove system
                  </button>
                </div>
              </div>
            )}
          </Card>

          <Card title="Live Ingestion Path">
            <div className="p-4 grid grid-cols-1 md:grid-cols-3 gap-3">
              <Step title="1. Configure" body="Save the tool URL, token, query/scope, polling interval, and allowed capabilities." />
              <Step title="2. Ingest" body="A connector worker polls APIs or receives webhooks and normalizes events into SOC alerts." />
              <Step title="3. Respond" body="Claude MCP analyzes cases; Torq, EDR, IAM, and ticketing actions require approval before execution." />
            </div>
          </Card>
        </div>
      </div>
    </div>
  );
}

function ToolRow({ tool, active, onClick }) {
  const template = TEMPLATES[tool.type] || TEMPLATES.CUSTOM;
  const Icon = template.icon;
  return (
    <button onClick={onClick} className={`w-full text-left p-4 hover:bg-ink-850 transition-colors ${active ? 'bg-accent/10' : ''}`}>
      <div className="flex items-center gap-3">
        <div className="w-10 h-10 rounded border border-ink-700 bg-ink-850 grid place-items-center text-accent">
          <Icon size={18} />
        </div>
        <div className="min-w-0 flex-1">
          <div className="text-sm font-semibold text-bone truncate">{tool.name}</div>
          <div className="text-2xs text-bone-muted mt-1">{tool.category}</div>
        </div>
        <span className={`text-2xs border rounded px-2 py-1 ${
          tool.status === 'READY'
            ? 'text-sev-low border-sev-low/30 bg-sev-low/10'
            : 'text-sev-medium border-sev-medium/30 bg-sev-medium/10'
        }`}>
          {tool.status}
        </span>
      </div>
    </button>
  );
}

function Field({ label, children }) {
  return (
    <label className="block">
      <span className="label block mb-1.5">{label}</span>
      {children}
    </label>
  );
}

function Info({ label, value }) {
  return (
    <div className="border border-ink-700 rounded bg-ink-850 p-3">
      <div className="text-2xs text-bone-muted uppercase">{label}</div>
      <div className="text-xs text-bone mt-1 break-words">{value}</div>
    </div>
  );
}

function Step({ title, body }) {
  return (
    <div className="border border-ink-700 rounded bg-ink-850 p-3">
      <div className="text-xs font-semibold text-bone">{title}</div>
      <div className="text-xs text-bone-dim mt-2 leading-relaxed">{body}</div>
    </div>
  );
}

function EmptyState({ title, body }) {
  return (
    <div className="min-h-[180px] grid place-items-center text-center p-6">
      <div>
        <div className="text-sm font-semibold text-bone">{title}</div>
        <div className="text-xs text-bone-muted mt-2 max-w-md">{body}</div>
      </div>
    </div>
  );
}
