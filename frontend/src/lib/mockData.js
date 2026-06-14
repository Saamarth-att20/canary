// Mock data layer. Toggle USE_MOCK = false to hit the real backend.
// All shapes mirror what the Java backend's DTOs return.

// Set to true to force mock data. By default the frontend hits the real backend
// at /api/v1/* (proxied through Vite to localhost:8080) — flip this if you want
// to demo without the backend running.
//
// Override at build time:  VITE_USE_MOCK=true npm run dev
export const USE_MOCK = import.meta.env.VITE_USE_MOCK === 'true';

const HOURS_24 = Array.from({ length: 24 }, (_, i) => i);
const DAYS_30 = Array.from({ length: 30 }, (_, i) => i);

// Seeded random so the dashboard is stable across reloads.
function seeded(seed) {
  let s = seed;
  return () => {
    s = (s * 9301 + 49297) % 233280;
    return s / 233280;
  };
}

function riskBand(score) {
  if (score >= 70) return 'ALARM';
  if (score >= 40) return 'WATCH';
  return 'CALM';
}

const FACTOR_DEFS = [
  { id: 'pr_churn', name: 'PR Churn', weight: 0.18 },
  { id: 'review_depth', name: 'Review Depth', weight: 0.14 },
  { id: 'commit_velocity', name: 'Commit Velocity', weight: 0.12 },
  { id: 'after_hours', name: 'After-Hours Activity', weight: 0.10 },
  { id: 'oncall_load', name: 'On-Call Load', weight: 0.20 },
  { id: 'jira_thrash', name: 'Jira Reopen Rate', weight: 0.13 },
  { id: 'slack_sentiment', name: 'Comms Stress', weight: 0.13 },
];

const SERVICES = [
  { id: 'svc_001', name: 'payments-api',     team: 'payments',     baseRisk: 82 },
  { id: 'svc_002', name: 'auth-gateway',     team: 'platform',     baseRisk: 71 },
  { id: 'svc_003', name: 'ledger-core',      team: 'payments',     baseRisk: 64 },
  { id: 'svc_004', name: 'notifications',    team: 'growth',       baseRisk: 52 },
  { id: 'svc_005', name: 'reports-worker',   team: 'data',         baseRisk: 47 },
  { id: 'svc_006', name: 'checkout-web',     team: 'commerce',     baseRisk: 38 },
  { id: 'svc_007', name: 'search-indexer',   team: 'discovery',    baseRisk: 31 },
  { id: 'svc_008', name: 'webhook-router',   team: 'platform',     baseRisk: 28 },
  { id: 'svc_009', name: 'image-pipeline',   team: 'media',        baseRisk: 22 },
  { id: 'svc_010', name: 'analytics-stream', team: 'data',         baseRisk: 19 },
  { id: 'svc_011', name: 'admin-console',    team: 'internal',     baseRisk: 14 },
  { id: 'svc_012', name: 'docs-site',        team: 'internal',     baseRisk: 8  },
];

function buildFactors(seedNum, score) {
  const rng = seeded(seedNum);
  // Distribute factor scores so that they roughly explain the overall risk.
  const skew = score / 100;
  return FACTOR_DEFS.map((f, i) => {
    const noise = (rng() - 0.5) * 30;
    const value = Math.max(0, Math.min(100, score * (0.6 + skew * 0.4) + noise * (1 - f.weight)));
    return {
      ...f,
      value: Math.round(value),
      zScore: +((value - 50) / 18).toFixed(2),
      contribution: +(value * f.weight).toFixed(1),
    };
  }).sort((a, b) => b.contribution - a.contribution);
}

function buildTrend(seedNum, currentScore) {
  const rng = seeded(seedNum + 999);
  return DAYS_30.map((d) => {
    const t = d / 29;
    // Drift toward current score over time, with noise.
    const drift = 30 + (currentScore - 30) * (t ** 1.8);
    const noise = (rng() - 0.5) * 12;
    return {
      day: d,
      date: new Date(Date.now() - (29 - d) * 86400_000).toISOString().slice(0, 10),
      risk: Math.max(0, Math.min(100, Math.round(drift + noise))),
    };
  });
}

function buildHourly(seedNum) {
  const rng = seeded(seedNum + 2222);
  return HOURS_24.map((h) => ({
    hour: h,
    commits: Math.round(rng() * (h >= 9 && h <= 18 ? 14 : 3)),
    prs: Math.round(rng() * (h >= 9 && h <= 18 ? 4 : 1)),
    reviews: Math.round(rng() * (h >= 9 && h <= 18 ? 6 : 1)),
  }));
}

export const services = SERVICES.map((s, idx) => {
  const seed = 1000 + idx * 37;
  const rng = seeded(seed);
  const score = Math.max(0, Math.min(100, s.baseRisk + Math.round((rng() - 0.5) * 8)));
  const trend = buildTrend(seed, score);
  const delta = score - trend[trend.length - 8].risk;
  return {
    ...s,
    score,
    band: riskBand(score),
    delta: Math.round(delta),
    factors: buildFactors(seed, score),
    trend,
    hourly: buildHourly(seed),
    topFactor: buildFactors(seed, score)[0].name,
    lastUpdated: new Date(Date.now() - Math.round(rng() * 18 * 60_000)).toISOString(),
  };
});

export const fleetTrend = (() => {
  // Aggregate fleet-wide risk: median across services per day.
  return DAYS_30.map((d) => {
    const all = services.map((s) => s.trend[d].risk).sort((a, b) => a - b);
    const median = all[Math.floor(all.length / 2)];
    const p90 = all[Math.floor(all.length * 0.9)];
    return {
      day: d,
      date: services[0].trend[d].date,
      median,
      p90,
    };
  });
})();

export const alerts = [
  {
    id: 'alt_2401',
    serviceId: 'svc_001',
    service: 'payments-api',
    severity: 'ALARM',
    score: 82,
    triggeredAt: new Date(Date.now() - 12 * 60 * 1000).toISOString(),
    summary: 'On-call load + PR churn spiking 2.4σ above 14-day baseline',
    explanation:
      'payments-api risk has elevated to 82/100 over the last 6 hours. The on-call engineer has handled 4 incidents in 3 days while PR merge times have tripled. Two senior reviewers are out this week, which correlates with reduced review depth. Recommend: delay the Thursday deploy, add a second reviewer to open PRs, and rotate on-call by Wednesday.',
    factors: ['oncall_load', 'pr_churn', 'review_depth'],
  },
  {
    id: 'alt_2398',
    serviceId: 'svc_002',
    service: 'auth-gateway',
    severity: 'ALARM',
    score: 71,
    triggeredAt: new Date(Date.now() - 47 * 60 * 1000).toISOString(),
    summary: 'After-hours commits at 4× baseline, Jira reopens trending up',
    explanation:
      'auth-gateway shows a sustained pattern of after-hours commits (4.1× baseline) over the last 9 days, concentrated in two contributors. Three Jira tickets reopened in the last 48 hours. Slack sentiment in #team-platform is below baseline. Suggested action: schedule a load-shedding review and confirm the on-call rotation for next sprint.',
    factors: ['after_hours', 'jira_thrash', 'slack_sentiment'],
  },
  {
    id: 'alt_2391',
    serviceId: 'svc_003',
    service: 'ledger-core',
    severity: 'WATCH',
    score: 64,
    triggeredAt: new Date(Date.now() - 3 * 60 * 60 * 1000).toISOString(),
    summary: 'Review depth degrading — average <1 reviewer per PR for 6 days',
    explanation:
      'ledger-core is approaching the alarm threshold. Review depth has fallen below 1 reviewer per PR for 6 consecutive days while commit velocity is up 23%. Historical pattern: ledger-core incidents have followed this signature in 3 of the last 4 cases.',
    factors: ['review_depth', 'commit_velocity'],
  },
  {
    id: 'alt_2387',
    serviceId: 'svc_004',
    service: 'notifications',
    severity: 'WATCH',
    score: 52,
    triggeredAt: new Date(Date.now() - 8 * 60 * 60 * 1000).toISOString(),
    summary: 'Sprint velocity delta -34%, two contributors out',
    explanation:
      'notifications service sprint velocity dropped 34% week-over-week with two key contributors on PTO. No active incidents but momentum loss may compound into delivery risk.',
    factors: ['commit_velocity'],
  },
  {
    id: 'alt_2375',
    serviceId: 'svc_001',
    service: 'payments-api',
    severity: 'WATCH',
    score: 58,
    triggeredAt: new Date(Date.now() - 26 * 60 * 60 * 1000).toISOString(),
    resolved: true,
    summary: 'Elevated PR churn — resolved after reviewer rotation',
    explanation: 'Auto-resolved after on-call rotation and review assignment update.',
    factors: ['pr_churn'],
  },
  {
    id: 'alt_2362',
    serviceId: 'svc_005',
    service: 'reports-worker',
    severity: 'WATCH',
    score: 47,
    triggeredAt: new Date(Date.now() - 2 * 86400 * 1000).toISOString(),
    resolved: true,
    summary: 'Jira reopen rate normalized',
    explanation: 'Reopen rate returned to baseline after the data team merged the spec fix.',
    factors: ['jira_thrash'],
  },
];

export const fleetSummary = {
  totalServices: services.length,
  alarmCount: services.filter((s) => s.band === 'ALARM').length,
  watchCount: services.filter((s) => s.band === 'WATCH').length,
  calmCount: services.filter((s) => s.band === 'CALM').length,
  medianRisk: Math.round(
    services.map((s) => s.score).sort((a, b) => a - b)[Math.floor(services.length / 2)]
  ),
  p90Risk: Math.round(
    services.map((s) => s.score).sort((a, b) => a - b)[Math.floor(services.length * 0.9)]
  ),
  predictedIncidents72h: services.filter((s) => s.score >= 65).length,
  signalsIngestedToday: 14823,
  lastIngestion: new Date(Date.now() - 23 * 1000).toISOString(),
};

export function getService(id) {
  return services.find((s) => s.id === id);
}
