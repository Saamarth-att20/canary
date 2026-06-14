# Architecture

## System overview

```
                       ┌─────────────────────────────────────────────────────┐
                       │                                                     │
   GitHub ────────┐    │    ┌──────────────────────┐    ┌────────────────┐   │
   Jira ──────────┼───▶│    │  Spring Boot         │───▶│  SQS Ingestion │   │
   PagerDuty ─────┤    │    │  /api/v1/webhooks/*  │    │     Queue      │   │
   Slack ─────────┘    │    │  (HMAC verify)       │    └────────┬───────┘   │
                       │    └──────────────────────┘             │           │
                       │                                          ▼           │
                       │                                  ┌────────────────┐ │
                       │                                  │  Ingestion     │ │
                       │                                  │  Worker        │ │
                       │                                  │  (parse +      │ │
                       │                                  │  persist)      │ │
                       │                                  └────────┬───────┘ │
                       │                                            │         │
                       │                              ┌─────────────┼─────┐   │
                       │                              ▼             ▼     ▼   │
                       │                       ┌─────────┐ ┌──────────┐ ┌──┐ │
                       │                       │ Signals │ │ Features │ │..│ │
                       │                       │  Table  │ │  Table   │ │  │ │
                       │                       └────┬────┘ └─────┬────┘ │..│ │
                       │                            │             │     │  │ │
                       │                            ▼             ▼     │..│ │
                       │                       ┌────────────────────┐   │  │ │
                       │                       │  Scoring Engine    │   │..│ │
                       │                       │  (z-scores ×       │   │  │ │
                       │                       │  weighted factors) │   │..│ │
                       │                       └─────────┬──────────┘   │  │ │
                       │                                 │              │..│ │
                       │                                 ▼              │  │ │
                       │                       ┌────────────────────┐   │..│ │
                       │                       │  RiskScores Table  │   │  │ │
                       │                       └─────────┬──────────┘   │..│ │
                       │                                 │              │  │ │
                       │                                 ▼              │..│ │
                       │                       ┌────────────────────┐   │  │ │
                       │                       │  AlertService      │   │..│ │
                       │                       │  (band → alert,    │   │  │ │
                       │                       │  Claude explainer) │   │..│ │
                       │                       └────────┬───────────┘   │  │ │
                       │                                │               │..│ │
                       │                                ▼               │  │ │
                       │              ┌─────────────────┴───────┐       │..│ │
                       │              ▼                          ▼       │  │ │
                       │      Slack incoming               PagerDuty    │..│ │
                       │      webhook                      Events API   │  │ │
                       │                                                │..│ │
                       └────────────────────────────────────────────────┘  │ │
                                                                            │ │
                                                       React Dashboard      │ │
                                                       (S3 + CloudFront) ◀──┘ │
                                                                              │
                                                              GET /api/v1/* ─▶
```

## Data flow

1. **Ingestion.** Third-party platforms POST to `/api/v1/webhooks/{source}?tenantId={id}`. The `WebhookController` verifies the platform's signature, hands the raw body to `IngestionService`, and returns 202 immediately.
2. **Parsing.** `IngestionService` is `@Async`. The matching `SignalParser` extracts zero or more normalized `Signal` objects.
3. **Service resolution.** `ServiceResolver` maps each signal's target (GitHub repo / Jira project / PagerDuty service / Slack channel) to the canonical Canary service id.
4. **Storage.** Signals are batched into DynamoDB.
5. **Feature extraction** (scheduled, every 5 minutes per service). Rolls up the last 24h of signals into a `FeatureVector`.
6. **Baselining.** Per-service 14-day rolling mean + standard deviation. Stored in the RiskScores table.
7. **Scoring.** `ScoringEngine` computes per-factor z-scores, maps to 0-100, weights, sums. Writes a `RiskScore`.
8. **Alerting.** `AlertService.evaluate(score)` checks for band transitions. On a worsening transition it creates an `Alert`, calls `AlertExplainer` for the natural-language rationale, and `AlertDispatcher` pushes to Slack/PagerDuty.
9. **Dashboard.** React reads via `/api/v1/fleet/*`, `/services`, `/services/:id`, `/alerts`.

## Tenancy

Multi-tenant. Every persistence operation includes a `tenantId` and DynamoDB partition keys are formed as `tenantId#serviceId`. The `X-Tenant-Id` header is set by the auth filter after JWT verification — never trusted from the client directly. Webhook secrets are per-tenant.

## Scaling notes

- **Webhook tier** is stateless. Horizontal scale via ECS service auto-scaling on `RequestCount`.
- **Ingestion worker** consumes SQS. Scale workers on `ApproximateNumberOfMessagesVisible`.
- **DynamoDB** is PAY_PER_REQUEST. The signals table has a 90-day TTL; long-term analytics export to S3 + Athena.
- **Scoring** runs scheduled. Backpressure is automatic — if a service has nothing new in the window the engine no-ops.
- **Slack/PagerDuty dispatch** is fire-and-forget; failures log and do not roll back the alert. A separate retry consumer handles failed dispatches from a DLQ.

## Security

- Webhook signature verification: GitHub HMAC-SHA256, PagerDuty v1 HMAC, Slack v0 with 5-minute replay window, Jira shared-secret-in-query (best Atlassian supports).
- All HMAC comparisons constant-time.
- Per-tenant secrets in Secrets Manager with a 5-minute in-process cache.
- IAM role least-privilege: backend can only touch the 5 Canary tables, the ingestion queues, and `secret:canary-${env}/tenants/*`.
- DynamoDB tables: SSE-enabled, PITR-enabled.
- Error responses never echo internal detail; every 5xx response includes an `errorId` for support correlation.

## Why this design

- **Webhook + async** keeps p99 webhook latency under 50ms regardless of how heavy the downstream processing is. Source platforms retry on 5xx — staying responsive matters.
- **Rule-based scoring (v1)** ships in weeks, is fully explainable, and produces training labels for a v2 ML model.
- **Per-factor z-scores** mean each tenant gets a custom baseline. A team that always commits at midnight isn't anomalous; that's just their schedule.
- **Band-transition alerting** prevents flapping. A service oscillating around 70 doesn't generate a new alert every cycle.
