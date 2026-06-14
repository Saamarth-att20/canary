import { useEffect, useState } from 'react';
import { Check, Zap, ArrowUpCircle } from 'lucide-react';
import TopBar from '../components/TopBar.jsx';
import Card from '../components/Card.jsx';
import { billing } from '../lib/api.js';

function price(cents) {
  if (cents === 0) return 'Free';
  return `$${(cents / 100).toLocaleString()}`;
}

function limitLabel(n) {
  return n < 0 ? 'Unlimited' : String(n);
}

export default function Billing() {
  const [status, setStatus] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState('');

  async function refresh() {
    try { setStatus(await billing.status()); }
    catch (e) { setError(e.message); }
  }

  useEffect(() => { refresh(); }, []);

  async function choose(plan) {
    setError(''); setBusy(plan);
    try {
      const res = await billing.checkout(plan);
      if (res.mode === 'stripe' && res.checkoutUrl) {
        window.location.href = res.checkoutUrl;  // off to Stripe Checkout
        return;
      }
      // manual mode — plan applied server-side
      await refresh();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy('');
    }
  }

  if (!status) {
    return (
      <div className="flex-1">
        <TopBar title="Billing" />
        <div className="p-6 text-xs text-bone-muted">{error || 'Loading…'}</div>
      </div>
    );
  }

  return (
    <div className="flex-1 min-w-0">
      <TopBar title="Billing" />
      <div className="p-6 space-y-5">

        {error && (
          <div className="text-2xs text-sev-critical bg-sev-critical/10 border border-sev-critical/30 rounded px-3 py-2">
            {error}
          </div>
        )}

        {!status.stripeEnabled && (
          <div className="text-2xs text-bone-dim bg-ink-850 border border-ink-700 rounded px-3 py-2">
            Billing is in manual mode — plan changes apply immediately and no payment is processed.
            Configure Stripe keys server-side to enable real checkout.
          </div>
        )}

        {/* Current plan + usage */}
        <div className="grid grid-cols-12 gap-4">
          <Card title="Current Plan" className="col-span-12 lg:col-span-4">
            <div className="p-5">
              <div className="flex items-center gap-2">
                <Zap size={18} className="text-accent" />
                <span className="text-xl font-semibold text-bone">{status.planName}</span>
              </div>
              <div className="text-2xs text-bone-muted mt-1">
                {price(status.monthlyPriceCents)}{status.monthlyPriceCents > 0 && ' / month'} · {status.status}
              </div>
              {status.currentPeriodEnd && (
                <div className="text-2xs text-bone-muted mt-2">
                  Renews {new Date(status.currentPeriodEnd).toLocaleDateString()}
                </div>
              )}
            </div>
          </Card>

          <Card title="Usage" className="col-span-12 lg:col-span-8">
            <div className="p-5 space-y-4">
              <UsageBar label="Services" used={status.servicesUsed} limit={status.servicesLimit} />
              <UsageBar label="Integrations" used={status.integrationsUsed} limit={status.integrationsLimit} />
              <div className="flex items-center justify-between text-xs">
                <span className="text-bone-dim">History retention</span>
                <span className="font-mono text-bone">{status.historyDays} days</span>
              </div>
            </div>
          </Card>
        </div>

        {/* Plans */}
        <div>
          <h2 className="text-xs font-semibold text-bone uppercase tracking-wide mb-2.5">Plans</h2>
          <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
            {status.availablePlans.map((p) => (
              <div key={p.plan}
                className={`card p-5 flex flex-col ${p.current ? 'border-accent/50' : ''}`}>
                <div className="flex items-center justify-between">
                  <span className="text-sm font-semibold text-bone">{p.name}</span>
                  {p.current && (
                    <span className="pill bg-accent/15 text-accent">Current</span>
                  )}
                </div>
                <div className="mt-2 mb-4">
                  <span className="text-2xl font-semibold text-bone">{price(p.monthlyPriceCents)}</span>
                  {p.monthlyPriceCents > 0 && <span className="text-2xs text-bone-muted"> / mo</span>}
                </div>
                <ul className="space-y-2 text-xs text-bone-dim flex-1">
                  <Feature>{limitLabel(p.maxServices)} services</Feature>
                  <Feature>{limitLabel(p.maxIntegrations)} integrations</Feature>
                  <Feature>{p.historyDays} days history</Feature>
                </ul>
                <button
                  disabled={p.current || busy === p.plan}
                  onClick={() => choose(p.plan)}
                  className={`mt-5 w-full text-sm font-medium rounded py-2 transition-colors flex items-center justify-center gap-1.5 ${
                    p.current
                      ? 'bg-ink-800 text-bone-muted cursor-default'
                      : 'bg-accent hover:bg-accent-hover text-white'
                  }`}
                >
                  {busy === p.plan ? 'Working…'
                    : p.current ? 'Active'
                    : <>Switch to {p.name} <ArrowUpCircle size={14} /></>}
                </button>
              </div>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
}

function UsageBar({ label, used, limit }) {
  const unlimited = limit < 0;
  const pct = unlimited ? 0 : Math.min(100, (used / Math.max(limit, 1)) * 100);
  const atLimit = !unlimited && used >= limit;
  return (
    <div>
      <div className="flex items-center justify-between text-xs mb-1.5">
        <span className="text-bone-dim">{label}</span>
        <span className="font-mono text-bone">
          {used}{unlimited ? '' : ` / ${limit}`}
          {unlimited && <span className="text-bone-muted ml-1">(unlimited)</span>}
        </span>
      </div>
      {!unlimited && (
        <div className="h-1.5 bg-ink-800 rounded-full overflow-hidden">
          <div className="h-full rounded-full"
            style={{ width: `${pct}%`, background: atLimit ? '#F0436E' : '#5B8DEF' }} />
        </div>
      )}
    </div>
  );
}

function Feature({ children }) {
  return (
    <li className="flex items-center gap-2">
      <Check size={13} className="text-sev-low shrink-0" />
      {children}
    </li>
  );
}
