# API Reference

Base URL: `https://api.canary.dev/api/v1` (or `http://localhost:8080/api/v1` locally).

All read endpoints require the `X-Tenant-Id` header.

## Health

### `GET /health`
Liveness. Returns `200 { status: "UP", service, timestamp }`.

### `GET /ready`
Readiness. Returns `200 { status: "READY", timestamp }` once DynamoDB and SQS are reachable.

## Fleet

### `GET /fleet/summary`
Top-of-dashboard fleet rollup.

```json
{
  "totalServices": 12,
  "alarmCount": 2,
  "watchCount": 3,
  "calmCount": 7,
  "medianRisk": 47,
  "p90Risk": 82,
  "predictedIncidents72h": 2,
  "signalsIngestedToday": 14823,
  "lastIngestion": "2026-05-25T18:42:10Z"
}
```

### `GET /fleet/trend`
30-day fleet risk trend (median and p90 across services).

```json
[
  { "day": 0, "date": "2026-04-26", "median": 32, "p90": 51 },
  { "day": 1, "date": "2026-04-27", "median": 35, "p90": 56 },
  ...
]
```

## Services

### `GET /services`
All services for the tenant, sorted by risk descending.

```json
[
  {
    "id": "svc_001",
    "name": "payments-api",
    "team": "payments",
    "score": 82,
    "band": "ALARM",
    "delta": 14,
    "topFactor": "On-Call Load",
    "factors": [
      { "id": "oncall_load", "name": "On-Call Load",
        "value": 88, "zScore": 2.1, "weight": 0.20, "contribution": 17.6 },
      ...
    ],
    "trend":   [ { "day": 0, "date": "2026-04-26", "risk": 45 }, ... ],
    "hourly":  [ { "hour": 0, "commits": 1, "prs": 0, "reviews": 0 }, ... ],
    "lastUpdated": "2026-05-25T18:41:54Z"
  }
]
```

### `GET /services/{serviceId}`
One service. Same shape as the list element. Returns `404 RESOURCE_NOT_FOUND` if the service doesn't exist or doesn't belong to the calling tenant.

## Alerts

### `GET /alerts`
Most recent 50 alerts for the tenant.

```json
[
  {
    "id": "alt_2401",
    "serviceId": "svc_001",
    "service": "payments-api",
    "severity": "ALARM",
    "score": 82,
    "triggeredAt": "2026-05-25T18:30:14Z",
    "resolved": false,
    "summary": "On-call load + PR churn spiking 2.4σ above baseline",
    "explanation": "payments-api risk has elevated to 82/100 ...",
    "factors": ["oncall_load", "pr_churn", "review_depth"]
  }
]
```

## Webhooks

All webhook endpoints require `?tenantId={id}` and a platform-appropriate signature.

### `POST /webhooks/github`
Headers: `X-Hub-Signature-256: sha256=<hex(hmac-sha256(secret, body))>`, `X-GitHub-Event`.
Returns `202` on success or `401 WEBHOOK_INVALID_SIGNATURE`.

### `POST /webhooks/jira`
Query: `&secret=<tenant-secret>`.
Returns `202` or `401`.

### `POST /webhooks/pagerduty`
Headers: `X-PagerDuty-Signature: v1=<hex>[,v1=<hex>]` (multiple sigs accepted during rotation).
Returns `202` or `401`.

### `POST /webhooks/slack`
Headers: `X-Slack-Signature: v0=<hex>`, `X-Slack-Request-Timestamp: <unix>`.
URL verification challenges (`type=url_verification`) are answered synchronously with the `challenge` value.
Returns `202` or `401`. Timestamps older than 5 minutes are rejected.

## Errors

Every error response uses one shape:

```json
{
  "errorId":   "550e8400-e29b-41d4-a716-446655440000",
  "timestamp": "2026-05-25T18:42:10Z",
  "status":    401,
  "code":      "WEBHOOK_INVALID_SIGNATURE",
  "message":   "Webhook signature verification failed."
}
```

| Code                       | Status | Meaning                                         |
|----------------------------|-------:|-------------------------------------------------|
| `WEBHOOK_INVALID_SIGNATURE`|    401 | HMAC or shared-secret check failed              |
| `MISSING_HEADER`           |    400 | A required header is absent                     |
| `MALFORMED_BODY`           |    400 | Request body could not be parsed as JSON        |
| `VALIDATION_FAILED`        |    400 | Field-level validation failed (detail in `message`) |
| `BAD_REQUEST`              |    400 | Other client error                              |
| `RESOURCE_NOT_FOUND`       |    404 | Resource doesn't exist or not owned by tenant   |
| `TENANT_ACCESS_DENIED`     |    403 | Cross-tenant access attempted                   |
| `INTERNAL_ERROR`           |    500 | Unhandled server error (include `errorId` in support requests) |
