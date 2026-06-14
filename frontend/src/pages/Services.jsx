import { useEffect, useState, useMemo } from 'react';
import { Search } from 'lucide-react';
import TopBar from '../components/TopBar.jsx';
import ServicesTable from '../components/ServicesTable.jsx';
import { api } from '../lib/api.js';

const FILTERS = [
  { key: 'ALL', label: 'All' },
  { key: 'ALARM', label: 'Critical' },
  { key: 'WATCH', label: 'Medium' },
  { key: 'CALM', label: 'Low' },
];

export default function Services() {
  const [services, setServices] = useState([]);
  const [filter, setFilter] = useState(() => {
    const p = new URLSearchParams(window.location.search).get('band');
    return p || 'ALL';
  });
  const [q, setQ] = useState('');
  const [sortKey, setSortKey] = useState('score');
  const [sortDir, setSortDir] = useState('desc');

  useEffect(() => {
    let mounted = true;
    function load() { api.services().then((s) => mounted && setServices(s)).catch(() => {}); }
    load();
    const id = setInterval(load, 15000);
    return () => { mounted = false; clearInterval(id); };
  }, []);

  function onSort(key) {
    if (key === sortKey) setSortDir(sortDir === 'asc' ? 'desc' : 'asc');
    else { setSortKey(key); setSortDir('desc'); }
  }

  const filtered = useMemo(() => {
    let out = services;
    if (filter !== 'ALL') out = out.filter((s) => s.band === filter);
    if (q) {
      const ql = q.toLowerCase();
      out = out.filter((s) => s.name.toLowerCase().includes(ql) || s.team.toLowerCase().includes(ql));
    }
    out = [...out].sort((a, b) => {
      let av = a[sortKey], bv = b[sortKey];
      if (typeof av === 'string') { av = av.toLowerCase(); bv = bv.toLowerCase(); }
      if (av < bv) return sortDir === 'asc' ? -1 : 1;
      if (av > bv) return sortDir === 'asc' ? 1 : -1;
      return 0;
    });
    return out;
  }, [services, filter, q, sortKey, sortDir]);

  return (
    <div className="flex-1 min-w-0">
      <TopBar title="Services" />
      <div className="p-6 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-1.5">
            {FILTERS.map((f) => (
              <button
                key={f.key}
                onClick={() => setFilter(f.key)}
                className={`text-2xs px-3 py-1.5 rounded border transition-colors ${
                  filter === f.key
                    ? 'bg-accent/15 border-accent/40 text-accent'
                    : 'border-ink-700 text-bone-dim hover:text-bone hover:border-ink-600'
                }`}
              >
                {f.label}
                {f.key !== 'ALL' && (
                  <span className="ml-1.5 opacity-60">{services.filter((s) => s.band === f.key).length}</span>
                )}
              </button>
            ))}
          </div>
          <div className="relative">
            <Search size={13} className="absolute left-3 top-1/2 -translate-y-1/2 text-bone-muted" />
            <input
              value={q}
              onChange={(e) => setQ(e.target.value)}
              placeholder="Filter services…"
              className="bg-ink-900 border border-ink-700 rounded pl-8 pr-3 py-1.5 text-xs text-bone placeholder:text-bone-muted focus:outline-none focus:border-accent w-52"
            />
          </div>
        </div>

        {filtered.length === 0 ? (
          <div className="card p-10 text-center text-xs text-bone-muted">No services match.</div>
        ) : (
          <ServicesTable services={filtered} sortKey={sortKey} sortDir={sortDir} onSort={onSort} />
        )}
      </div>
    </div>
  );
}
