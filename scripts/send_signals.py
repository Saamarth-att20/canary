#!/usr/bin/env python3
"""
Canary — fake signal generator.

Sends realistic GitHub / Jira / PagerDuty / Slack webhook events to a running
Canary backend so you can watch risk scores move in real time on the dashboard.

Usage:
    python send_signals.py                 # one burst of mixed events
    python send_signals.py --watch         # continuous: a burst every 10s
    python send_signals.py --service payments-api --stress   # hammer one service
    python send_signals.py --host http://localhost:8080 --tenant demo

The backend's `local` profile uses a single dev secret ("dev-secret") for every
source, so this script signs each request the same way the real platforms do.

Requires: Python 3.8+, `requests`  (pip install requests)
"""

import argparse
import hashlib
import hmac
import json
import random
import time
from datetime import datetime, timezone

try:
    import requests
except ImportError:
    raise SystemExit("Install requests first:  pip install requests")

SECRET = "dev-secret"  # matches InMemoryTenantSecretRepository default

# Services the local backend seeds (DataBootstrap). Map name -> external ids.
SERVICES = [
    "payments-api", "auth-gateway", "ledger-core", "notifications",
    "reports-worker", "checkout-web", "search-indexer", "webhook-router",
    "image-pipeline", "analytics-stream", "admin-console", "docs-site",
]

USERS = ["sam", "alex", "priya", "jordan", "mei", "diego", "tariq", "nina"]


def now_iso():
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def repo_for(service):       return f"demo-org/{service}"
def jira_project_for(s):     return s.upper().replace("-", "")
def pd_service_for(s):       return f"PD-svc_{SERVICES.index(s)+1:03d}"
def slack_channel_for(s):    return f"C-svc_{SERVICES.index(s)+1:03d}"


# ── signature helpers ──────────────────────────────────────────────────

def hmac_hex(body: str) -> str:
    return hmac.new(SECRET.encode(), body.encode(), hashlib.sha256).hexdigest()


def post(host, tenant, path, body_obj, headers):
    body = json.dumps(body_obj)
    url = f"{host}/api/v1/webhooks/{path}?tenantId={tenant}"
    r = requests.post(url, data=body,
                      headers={"Content-Type": "application/json", **headers},
                      timeout=5)
    return r


# ── event builders ─────────────────────────────────────────────────────

def github_pr(service, reopened=False):
    body = {
        "action": "reopened" if reopened else "opened",
        "repository": {"full_name": repo_for(service)},
        "pull_request": {
            "user": {"login": random.choice(USERS)},
            "updated_at": now_iso(),
            "number": random.randint(100, 999),
            "additions": random.randint(10, 400),
            "deletions": random.randint(5, 200),
            "changed_files": random.randint(1, 20),
            "merged": False,
        },
    }
    return ("github", body, {"X-Hub-Signature-256": "sha256=" + hmac_hex(json.dumps(body)),
                             "X-GitHub-Event": "pull_request"})


def github_force_push(service):
    commits = [{"id": hashlib.sha1(str(random.random()).encode()).hexdigest(),
                "timestamp": now_iso(),
                "author": {"username": random.choice(USERS)}}
               for _ in range(random.randint(1, 4))]
    body = {
        "repository": {"full_name": repo_for(service)},
        "pusher": {"name": random.choice(USERS)},
        "forced": True,
        "ref": "refs/heads/main",
        "commits": commits,
    }
    return ("github", body, {"X-Hub-Signature-256": "sha256=" + hmac_hex(json.dumps(body)),
                             "X-GitHub-Event": "push"})


def pagerduty_incident(service):
    body = {
        "event": {
            "event_type": "incident.triggered",
            "occurred_at": now_iso(),
            "data": {
                "id": f"INC-{random.randint(1000,9999)}",
                "service": {"id": pd_service_for(service)},
                "urgency": "high",
                "title": "Elevated error rate",
                "assignees": [{"summary": random.choice(USERS)}],
            },
        }
    }
    return ("pagerduty", body, {"X-PagerDuty-Signature": "v1=" + hmac_hex(json.dumps(body))})


def jira_reopen(service):
    key = f"{jira_project_for(service)}-{random.randint(100,999)}"
    body = {
        "webhookEvent": "jira:issue_updated",
        "issue": {"key": key, "fields": {"updated": now_iso(),
                  "reporter": {"name": random.choice(USERS)}}},
        "changelog": {"items": [{"field": "status", "fromString": "Done", "toString": "Reopened"}]},
    }
    return ("jira", body, {"X-Atlassian-Webhook-Identifier": "test"})  # jira uses ?secret=, added below


def slack_stress(service):
    phrases = ["this is broken in prod", "we have an outage", "rolling back asap",
               "critical incident on the payments flow", "p1 fire, need eyes now"]
    body = {
        "type": "event_callback",
        "event": {
            "type": "message",
            "user": random.choice(USERS),
            "channel": slack_channel_for(service),
            "text": random.choice(phrases),
            "ts": f"{time.time():.6f}",
        },
    }
    ts = str(int(time.time()))
    basestring = f"v0:{ts}:{json.dumps(body)}"
    sig = "v0=" + hmac.new(SECRET.encode(), basestring.encode(), hashlib.sha256).hexdigest()
    return ("slack", body, {"X-Slack-Signature": sig, "X-Slack-Request-Timestamp": ts})


# ── orchestration ──────────────────────────────────────────────────────

def send_one(host, tenant, builder, service):
    path, body, headers = builder(service)
    # Jira verifies via ?secret= query param, not a header
    if path == "jira":
        url = f"{host}/api/v1/webhooks/jira?tenantId={tenant}&secret={SECRET}"
        r = requests.post(url, data=json.dumps(body),
                          headers={"Content-Type": "application/json", **headers}, timeout=5)
    else:
        r = post(host, tenant, path, body, headers)
    status = "ok" if r.status_code in (200, 202) else f"FAIL {r.status_code}"
    print(f"  {path:10s} -> {service:18s} [{status}]")
    return r.status_code in (200, 202)


def burst(host, tenant, service=None, stress=False):
    builders = [github_pr, github_force_push, pagerduty_incident, jira_reopen, slack_stress]
    n = random.randint(6, 12)
    print(f"Sending burst of {n} events...")
    ok = 0
    for _ in range(n):
        svc = service or random.choice(SERVICES)
        if stress:
            # weight toward the high-signal events
            b = random.choice([github_force_push, pagerduty_incident, slack_stress, jira_reopen])
        else:
            b = random.choice(builders)
        if send_one(host, tenant, b, svc):
            ok += 1
        time.sleep(0.1)
    print(f"Done: {ok}/{n} accepted.\n")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--host", default="http://localhost:8080")
    ap.add_argument("--tenant", default="demo")
    ap.add_argument("--service", help="target one service (e.g. payments-api)")
    ap.add_argument("--stress", action="store_true", help="weight toward high-risk signals")
    ap.add_argument("--watch", action="store_true", help="continuous bursts every 10s")
    args = ap.parse_args()

    # sanity: backend up?
    try:
        h = requests.get(f"{args.host}/api/v1/health", timeout=3)
        print(f"Backend health: {h.json().get('status')}  ({args.host})\n")
    except Exception as e:
        raise SystemExit(f"Can't reach backend at {args.host} — is it running?\n  {e}")

    if args.watch:
        print("Watch mode — Ctrl+C to stop.\n")
        try:
            while True:
                burst(args.host, args.tenant, args.service, args.stress)
                time.sleep(10)
        except KeyboardInterrupt:
            print("\nStopped.")
    else:
        burst(args.host, args.tenant, args.service, args.stress)
        print("Tip: scores recompute on the backend's 5-min schedule. Use --watch to keep feeding,")
        print("or restart the backend to re-seed baseline history.")


if __name__ == "__main__":
    main()
