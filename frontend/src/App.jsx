import { Routes, Route } from 'react-router-dom';
import { AuthProvider, useAuth } from './lib/AuthContext.jsx';
import Sidebar from './components/Sidebar.jsx';
import Login from './pages/Login.jsx';
import Overview from './pages/Overview.jsx';
import Services from './pages/Services.jsx';
import ServiceDetail from './pages/ServiceDetail.jsx';
import Alerts from './pages/Alerts.jsx';
import Signals from './pages/Signals.jsx';
import Integrations from './pages/Integrations.jsx';
import Billing from './pages/Billing.jsx';
import Settings from './pages/Settings.jsx';

function Shell() {
  const { user, loading } = useAuth();

  if (loading) {
    return (
      <div className="min-h-screen grid place-items-center bg-ink-950 text-xs text-bone-muted">
        Loading…
      </div>
    );
  }

  if (!user) return <Login />;

  return (
    <div className="flex min-h-screen bg-ink-950">
      <Sidebar />
      <main className="flex-1 min-w-0">
        <Routes>
          <Route path="/" element={<Overview />} />
          <Route path="/services" element={<Services />} />
          <Route path="/services/:id" element={<ServiceDetail />} />
          <Route path="/alerts" element={<Alerts />} />
          <Route path="/signals" element={<Signals />} />
          <Route path="/integrations" element={<Integrations />} />
          <Route path="/billing" element={<Billing />} />
          <Route path="/settings" element={<Settings />} />
        </Routes>
      </main>
    </div>
  );
}

export default function App() {
  return (
    <AuthProvider>
      <Shell />
    </AuthProvider>
  );
}
