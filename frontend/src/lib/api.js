import { USE_MOCK, services, alerts, fleetSummary, fleetTrend, getService } from './mockData.js';

const API_BASE = import.meta.env.VITE_API_BASE || '/api/v1';
const TOKEN_KEY = 'canary_token';
const REFRESH_KEY = 'canary_refresh';

// ── token helpers ──────────────────────────────────────────────────
export function getToken() {
  try { return localStorage.getItem(TOKEN_KEY); } catch { return null; }
}
export function setToken(t) {
  try { t ? localStorage.setItem(TOKEN_KEY, t) : localStorage.removeItem(TOKEN_KEY); } catch { /* ignore */ }
}
export function getRefreshToken() {
  try { return localStorage.getItem(REFRESH_KEY); } catch { return null; }
}
export function setRefreshToken(t) {
  try { t ? localStorage.setItem(REFRESH_KEY, t) : localStorage.removeItem(REFRESH_KEY); } catch { /* ignore */ }
}
export function clearToken() { setToken(null); setRefreshToken(null); }

// Callback the app sets so a 401 anywhere can bounce the user to login.
let onUnauthorized = null;
export function setUnauthorizedHandler(fn) { onUnauthorized = fn; }

// Single-flight refresh: if many calls 401 at once, only one refresh runs.
let refreshInFlight = null;
async function tryRefresh() {
  const refreshToken = getRefreshToken();
  if (!refreshToken) return false;
  if (!refreshInFlight) {
    refreshInFlight = fetch(`${API_BASE}/auth/refresh`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ refreshToken }),
    })
      .then(async (res) => {
        if (!res.ok) return false;
        const body = await res.json();
        setToken(body.token);
        if (body.refreshToken) setRefreshToken(body.refreshToken);
        return true;
      })
      .catch(() => false)
      .finally(() => { const p = refreshInFlight; setTimeout(() => { if (refreshInFlight === p) refreshInFlight = null; }, 0); });
  }
  return refreshInFlight;
}

async function rawFetch(path, options, token) {
  return fetch(`${API_BASE}${path}`, {
    ...options,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(options.headers || {}),
    },
  });
}

async function fetchJson(path, options = {}) {
  let res = await rawFetch(path, options, getToken());

  // On 401, attempt one silent refresh, then retry the original request.
  if (res.status === 401) {
    const refreshed = await tryRefresh();
    if (refreshed) {
      res = await rawFetch(path, options, getToken());
    }
    if (res.status === 401) {
      clearToken();
      if (onUnauthorized) onUnauthorized();
      throw new Error('Unauthorized');
    }
  }
  if (!res.ok) {
    let msg = `API ${path} failed: ${res.status}`;
    try { const body = await res.json(); if (body.message) msg = body.message; } catch { /* ignore */ }
    throw new Error(msg);
  }
  // Some endpoints return 204 or 200 with no body (e.g. addMapping, disconnect).
  // Calling .json() on an empty body throws "Unexpected end of JSON input".
  const contentLength = res.headers.get('content-length');
  const contentType = res.headers.get('content-type') || '';
  if (res.status === 204 || contentLength === '0' || !contentType.includes('application/json')) {
    return null;
  }
  return res.json();
}

// ── auth ───────────────────────────────────────────────────────────
export const auth = {
  config: () => fetchJson('/config'),
  signup: (email, password, orgName) =>
    fetchJson('/auth/signup', { method: 'POST', body: JSON.stringify({ email, password, orgName }) }),
  login: (email, password) =>
    fetchJson('/auth/login', { method: 'POST', body: JSON.stringify({ email, password }) }),
  me: () => fetchJson('/auth/me'),
};

// ── data ───────────────────────────────────────────────────────────
export const api = {
  fleetSummary: async () => USE_MOCK ? fleetSummary : fetchJson('/fleet/summary'),
  fleetTrend: async () => USE_MOCK ? fleetTrend : fetchJson('/fleet/trend'),
  services: async () => USE_MOCK ? services : fetchJson('/services'),
  service: async (id) => USE_MOCK ? getService(id) : fetchJson(`/services/${id}`),
  alerts: async () => USE_MOCK ? alerts : fetchJson('/alerts'),
};

// ── billing (Layer 4) ──────────────────────────────────────────────
export const billing = {
  status: () => fetchJson('/billing/status'),
  checkout: (plan) =>
    fetchJson('/billing/checkout', { method: 'POST', body: JSON.stringify({ plan }) }),
};

// ── commit risk analysis (Layer 5+) ───────────────────────────────
export const analysis = {
  forService: (serviceId) => fetchJson(`/services/${serviceId}/analysis`),
};

export const auditLog = {
  recent: (limit = 50) => fetchJson(`/audit?limit=${limit}`),
};
export const integrations = {
  list: () => fetchJson('/integrations'),
  connect: (source) =>
    fetchJson('/integrations', { method: 'POST', body: JSON.stringify({ source }) }),
  rotateSecret: (source) =>
    fetchJson(`/integrations/${source}/rotate-secret`, { method: 'POST' }),
  disconnect: (source) =>
    fetchJson(`/integrations/${source}`, { method: 'DELETE' }),
  listMappings: () => fetchJson('/integrations/mappings'),
  addMapping: (source, externalId, serviceId) =>
    fetchJson('/integrations/mappings', {
      method: 'POST',
      body: JSON.stringify({ source, externalId, serviceId }),
    }),
  deleteMapping: (source, externalId) =>
    fetchJson(`/integrations/mappings?source=${source}&externalId=${encodeURIComponent(externalId)}`,
      { method: 'DELETE' }),
};

export const soc = {
  summary: () => fetchJson('/soc/summary'),
  tools: () => fetchJson('/soc/tools'),
  addTool: (tool) =>
    fetchJson('/soc/tools', { method: 'POST', body: JSON.stringify(tool) }),
  testTool: (id) => fetchJson(`/soc/tools/${id}/test`, { method: 'POST' }),
  syncTool: (id) => fetchJson(`/soc/tools/${id}/sync`, { method: 'POST' }),
  deleteTool: (id) => fetchJson(`/soc/tools/${id}`, { method: 'DELETE' }),
  alerts: () => fetchJson('/soc/alerts'),
  ingestAlert: (alert) => fetchJson('/soc/alerts', { method: 'POST', body: JSON.stringify(alert) }),
  caseDetail: (caseId = 'case-001') => fetchJson(`/soc/cases/${caseId}`),
  actions: () => fetchJson('/soc/actions'),
  decide: (actionId, decision = 'approve', note = '') =>
    fetchJson('/soc/actions', {
      method: 'POST',
      body: JSON.stringify({ actionId, decision, note }),
    }),
};
