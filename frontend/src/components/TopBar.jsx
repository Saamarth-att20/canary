import { useState, useRef, useEffect } from 'react';
import { Search, Bell, LogOut } from 'lucide-react';
import { useAuth } from '../lib/AuthContext.jsx';

export default function TopBar({ title, subtitle, children }) {
  const { user, logout, authRequired } = useAuth();
  const [menuOpen, setMenuOpen] = useState(false);
  const ref = useRef(null);

  useEffect(() => {
    function onClick(e) { if (ref.current && !ref.current.contains(e.target)) setMenuOpen(false); }
    document.addEventListener('mousedown', onClick);
    return () => document.removeEventListener('mousedown', onClick);
  }, []);

  const initials = (user?.email || 'DT').slice(0, 2).toUpperCase();
  const label = user?.email || 'demo-tenant';

  return (
    <div className="h-14 border-b border-ink-700 bg-ink-950/80 backdrop-blur sticky top-0 z-30 flex items-center justify-between px-6">
      <div className="flex items-center gap-3">
        <span className="text-sm font-semibold text-bone tracking-tight">Canary SOC</span>
        <span className="text-bone-muted">/</span>
        <div className="flex flex-col">
          <h1 className="text-base font-semibold text-bone leading-tight">{title}</h1>
          {subtitle && <p className="text-2xs text-bone-muted leading-tight hidden lg:block">{subtitle}</p>}
        </div>
        {children}
      </div>

      <div className="flex items-center gap-3">
        <div className="relative hidden md:block">
          <Search size={14} className="absolute left-3 top-1/2 -translate-y-1/2 text-bone-muted" />
          <input
            placeholder="Search…"
            className="bg-ink-900 border border-ink-700 rounded pl-8 pr-3 py-1.5 text-xs text-bone placeholder:text-bone-muted focus:outline-none focus:border-accent w-56"
          />
        </div>
        <button className="w-8 h-8 rounded grid place-items-center text-bone-dim hover:text-bone hover:bg-ink-850 transition-colors">
          <Bell size={16} />
        </button>

        <div className="relative pl-3 border-l border-ink-700" ref={ref}>
          <button
            onClick={() => setMenuOpen((o) => !o)}
            className="flex items-center gap-2 hover:opacity-80 transition-opacity"
          >
            <div className="w-7 h-7 rounded-full bg-accent/20 border border-accent/30 grid place-items-center text-2xs font-semibold text-accent">
              {initials}
            </div>
            <span className="text-xs text-bone-dim hidden lg:block max-w-[160px] truncate">{label}</span>
          </button>

          {menuOpen && (
            <div className="absolute right-0 top-full mt-2 w-48 card py-1 z-50 shadow-xl">
              <div className="px-3 py-2 border-b border-ink-700">
                <div className="text-xs text-bone truncate">{label}</div>
                <div className="text-2xs text-bone-muted mt-0.5">{user?.role || 'MEMBER'}</div>
              </div>
              {authRequired ? (
                <button
                  onClick={logout}
                  className="w-full flex items-center gap-2 px-3 py-2 text-xs text-bone-dim hover:text-bone hover:bg-ink-850 transition-colors"
                >
                  <LogOut size={13} /> Sign out
                </button>
              ) : (
                <div className="px-3 py-2 text-2xs text-bone-muted">Demo mode (no auth)</div>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
