# Testing Canary with live data

This walks through seeing real-time data flow through the whole pipeline:
webhook → parse → store → score → dashboard.

## Prerequisites

- Backend running (`mvn spring-boot:run` from `backend/`, uses the `local` profile by default)
- Frontend running (`npm run dev` from `frontend/`)
- Python 3.8+ with `requests` (`pip install requests`)

## What the local profile does automatically

On startup the backend:
1. Seeds 12 services with 30 days of synthetic history (so the dashboard isn't empty)
2. Registers integration → service mappings (so fake webhooks route correctly)
3. Re-scores every service every 20 seconds (sped up from the 5-min production default)

So the moment you open http://localhost:5173 you'll see a populated dashboard.

## Sending fake signals

The generator script lives in `scripts/send_signals.py`. It signs each request
exactly like the real platforms (GitHub HMAC, Slack v0, PagerDuty v1, Jira secret),
using the local dev secret.

### One burst of mixed events
```bash
cd scripts
python send_signals.py
```
You'll see output like:
```
Backend health: UP  (http://localhost:8080)
Sending burst of 9 events...
  github     -> payments-api       [ok]
  slack      -> auth-gateway       [ok]
  pagerduty  -> ledger-core        [ok]
  ...
Done: 9/9 accepted.
```

### Continuous feed (best for a live demo)
```bash
python send_signals.py --watch
```
Sends a burst every 10 seconds until you Ctrl+C. Leave this running, open the
dashboard, and within ~20s (the next scoring cycle) you'll see scores shift,
new alerts appear, and the activity charts move.

### Hammer one service to push it into ALARM
```bash
python send_signals.py --service payments-api --stress --watch
```
`--stress` weights toward high-signal events (force-pushes, incidents, Slack stress
messages). Point it at one service and within a minute or two its risk score climbs
and it should cross into the Critical band, firing an alert you'll see on the
Alerts page.

### Options
```
--host    backend URL          (default http://localhost:8080)
--tenant  tenant id            (default demo)
--service target one service   (e.g. payments-api)
--stress  weight high-risk     (flag)
--watch   continuous bursts    (flag)
```

## What to watch on the dashboard

- **Overview** → the donut counts and stat tiles refresh every 15s
- **Services** → risk scores and the 7d-trend sparklines update as new scores land
- **Alerts** → when a service crosses 70 (Critical), a new alert appears with a
  generated explanation (templated locally since the Claude API is off by default)
- **Service detail** → the 24h activity bar chart reflects the events you're sending

## Demo script (the 90-second version)

1. Open the dashboard on Overview — "here's the fleet, median risk, severity breakdown"
2. Click into a mid-risk service — "here's the 7-factor breakdown and the trend"
3. In a terminal: `python send_signals.py --service notifications --stress --watch`
4. Back to the dashboard — "watch notifications climb as the signals come in"
5. Within a minute it crosses into Critical → flip to the Alerts page to show the
   alert that just fired with its explanation

## Resetting

The local backend stores everything in memory. To wipe and re-seed:
just restart the backend (Ctrl+C, `mvn spring-boot:run` again). Fresh 30-day
history, clean alert list.

## Turning on real Claude explanations (optional)

Alert explanations fall back to a deterministic template locally. To use the real
Claude API:
```bash
export CANARY_ANTHROPIC_ENABLED=true
export ANTHROPIC_API_KEY=sk-ant-...
mvn spring-boot:run
```
