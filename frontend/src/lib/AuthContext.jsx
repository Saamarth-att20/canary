import { createContext, useContext, useState, useEffect, useCallback } from 'react';
import { auth, getToken, setToken, setRefreshToken, clearToken, setUnauthorizedHandler } from './api.js';
import { USE_MOCK } from './mockData.js';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);
  // null = unknown yet; true/false once the backend /config probe returns.
  const [authRequired, setAuthRequired] = useState(null);

  const logout = useCallback(() => {
    clearToken();
    setUser(null);
  }, []);

  useEffect(() => {
    setUnauthorizedHandler(() => { clearToken(); setUser(null); });
  }, []);

  useEffect(() => {
    // Mock mode is always an auth-free demo session.
    if (USE_MOCK) {
      setAuthRequired(false);
      setUser({ email: 'demo@canary.dev', tenantId: 'demo', role: 'ADMIN' });
      setLoading(false);
      return;
    }

    // Ask the backend whether auth is enforced (local profile = no, postgres = yes).
    auth.config()
      .then((cfg) => {
        const required = !!cfg.authRequired;
        setAuthRequired(required);

        if (!required) {
          // Auth-free backend (local profile): synthesize a demo session.
          setUser({ email: 'demo@canary.dev', tenantId: 'demo', role: 'ADMIN' });
          setLoading(false);
          return;
        }

        // Auth enforced: resume an existing token if present.
        const token = getToken();
        if (!token) { setLoading(false); return; }
        auth.me()
          .then((me) => setUser({ email: me.email || '', tenantId: me.tenantId, role: me.role }))
          .catch(() => clearToken())
          .finally(() => setLoading(false));
      })
      .catch(() => {
        // Backend unreachable — assume auth required and show login.
        setAuthRequired(true);
        setLoading(false);
      });
  }, []);

  async function login(email, password) {
    const res = await auth.login(email, password);
    setToken(res.token);
    if (res.refreshToken) setRefreshToken(res.refreshToken);
    setUser({ email: res.email, tenantId: res.tenantId, role: res.role });
  }

  async function signup(email, password, orgName) {
    const res = await auth.signup(email, password, orgName);
    setToken(res.token);
    if (res.refreshToken) setRefreshToken(res.refreshToken);
    setUser({ email: res.email, tenantId: res.tenantId, role: res.role });
  }

  return (
    <AuthContext.Provider value={{ user, loading, login, signup, logout, authRequired }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used within AuthProvider');
  return ctx;
}
