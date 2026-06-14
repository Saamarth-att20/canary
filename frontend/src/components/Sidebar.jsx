import { NavLink } from 'react-router-dom';
import {
  LayoutDashboard, ShieldAlert, Workflow, Radio, Settings, Plug, CreditCard,
} from 'lucide-react';
import { useAuth } from '../lib/AuthContext.jsx';

const NAV = [
  { to: '/', label: 'Command', icon: LayoutDashboard, end: true },
  { to: '/alerts', label: 'Triage', icon: ShieldAlert },
  { to: '/services', label: 'Cases', icon: Workflow },
  { to: '/signals', label: 'Signals', icon: Radio },
  { to: '/integrations', label: 'Connect', icon: Plug },
  { to: '/billing', label: 'Billing', icon: CreditCard, authOnly: true },
  { to: '/settings', label: 'Settings', icon: Settings },
];

export default function Sidebar() {
  const { authRequired } = useAuth();
  const items = NAV.filter((n) => !n.authOnly || authRequired);
  return (
    <aside className="w-[68px] shrink-0 border-r border-ink-700 bg-ink-950 flex flex-col items-center h-screen sticky top-0">
      {/* Brand mark */}
      <div className="h-14 flex items-center justify-center w-full border-b border-ink-700">
        <div className="w-8 h-8 rounded-lg bg-accent/15 border border-accent/30 grid place-items-center">
          <svg viewBox="0 0 24 24" className="w-4 h-4">
            <path
              d="M12 3 L14 9 L20 9 L15 13 L17 19 L12 15 L7 19 L9 13 L4 9 L10 9 Z"
              fill="#5B8DEF"
            />
          </svg>
        </div>
      </div>

      {/* Nav */}
      <nav className="flex-1 w-full pt-2">
        {items.map(({ to, label, icon: Icon, end }) => (
          <NavLink
            key={to}
            to={to}
            end={end}
            className={({ isActive }) =>
              `nav-item relative ${isActive ? 'text-accent' : ''}`
            }
            title={label}
          >
            {({ isActive }) => (
              <>
                {isActive && (
                  <span className="absolute left-0 top-1/2 -translate-y-1/2 h-7 w-0.5 bg-accent rounded-r" />
                )}
                <Icon size={18} strokeWidth={1.75} />
                <span className="text-[10px] font-medium">{label}</span>
              </>
            )}
          </NavLink>
        ))}
      </nav>
    </aside>
  );
}
