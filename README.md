# Canary

> Behavioral early-warning system for engineering teams and security operations.
> Human signals lead system signals by hours — sometimes days.

Canary ingests developer activity from GitHub, Jira, PagerDuty, and Slack, computes a **0–100 risk score** per service across 7 weighted behavioral factors, and surfaces warnings 24–72 hours before likely incidents. An autonomous agent layer can then act on those signals — paging on-call, reassigning PRs, opening Jira tickets, and posting Slack alerts — with a full immutable audit trail. A SOC copilot module extends the platform into security operations, ingesting alerts from GitHub code scanning, Dependabot, and custom sources for AI-assisted triage.

---

## Architecture overview

```
canary/
├── backend/        Java 17 + Spring Boot 3.2 REST API
├── frontend/       React 18 + Vite + Tailwind CSS dashboard
├── infra/          Terraform — AWS DynamoDB, SQS, S3, CloudFront, IAM
├── docs/           Architecture, API reference, signal catalog, deployment
├── scripts/        Secret generation, signal simulation
├── docker-compose.yml
└── docker-compose.prod.yml
```

### Backend package structure

| Package | Responsibility |
|---|---|
| `agent` | Autonomous action execution (PagerDuty, GitHub, Jira, Slack) + scoped API key management + immutable audit log |
| `soc` | SOC copilot — tool connections, alert ingestion, case triage, action approval |
| `scoring` | Feature extraction, baseline computation, 7-factor weighted risk scoring |
| `service` | Alert lifecycle, fleet summarization, commit risk analysis via Claude API |
| `auth` | JWT access + refresh token authentication |
| `billing` | Stripe Checkout integration, plan limits, webhook handling |
| `parser` | GitHub, Jira, PagerDuty, Slack webhook parsers |
| `security` | Rate limiting, scope enforcement, webhook HMAC verification, AES-256-GCM secret encryption |
| `bootstrap` | Tenant provisioning, demo data seeding |

---

## Tech stack

| Layer | Technology |
|---|---|
| Frontend | React 18, Vite, Tailwind CSS, Recharts, Framer Motion |
| Backend | Java 17, Spring Boot 3.2.5, Lombok, Spring Security, Flyway |
| Database | PostgreSQL (production), AWS DynamoDB (signals + risk scores) |
| Queue | AWS SQS |
| Infra | AWS S3, CloudFront, Secrets Manager, IAM — Terraform managed |
| AI | Anthropic Claude API (claude-sonnet-4-6) — risk explanations + agent action recommendations |
| Billing | Stripe Checkout + webhook reconciliation |
| Integrations | GitHub, Jira, PagerDuty, Slack webhooks |
| DevOps | Docker, Docker Compose, GitHub Actions CI/CD |

---

## The 7 risk factors

| ID | Factor | Weight | What it captures |
|---|---|---|---|
| `oncall_load` | On-Call Load | 0.20 | Incidents per on-call engineer over the rotation window |
| `pr_churn` | PR Churn | 0.18 | Force-pushes, reopened PRs, abandoned branches as share of PR volume |
| `review_depth` | Review Depth | 0.14 | Reviewers per PR, comment density, change-request rate vs baseline |
| `jira_thrash` | Jira Reopen Rate | 0.13 | Issues reopened within 7 days as share of resolved |
| `slack_sentiment` | Comms Stress | 0.13 | Stress-lexicon density + after-hours messaging in service channels |
| `commit_velocity` | Commit Velocity | 0.12 | Commits per active contributor over rolling window vs baseline |
| `after_hours` | After-Hours Activity | 0.10 | Commits and messages outside the team's working hours |

Weights sum to 1.0 and are configurable per tenant.

## Risk bands

| Band | Score | Behavior |
|---|---|---|
| CALM | 0–39 | No alerts |
| WATCH | 40–69 | Daily digest to `#canary-alerts` |
| ALARM | 70–100 | Immediate Slack alert + PagerDuty incident |

---

## Agent actions

When a service enters ALARM band, Canary's agent layer can act autonomously via scoped API keys (`cnry_` prefix, BCrypt-hashed, per-tenant, rate-tiered):

| Action | What it does |
|---|---|
| `PAGE_ONCALL` | Triggers a PagerDuty incident via Events API v2 |
| `DEFER_INCIDENT` | Acknowledges an existing PagerDuty incident |
| `REASSIGN_PR` | Adds a reviewer to a GitHub pull request |
| `OPEN_JIRA_TICKET` | Creates a Jira task with full Atlassian Document Format description |
| `POST_SLACK_ALERT` | Posts a formatted Block Kit message to a Slack webhook |

Every execution — success or failure — is written to an immutable audit log with tenant ID, key prefix, action type, service ID, request payload, outcome, and timestamp.

---

## SOC copilot

The `/api/v1/soc` module provides AI-assisted security operations triage:

- **Tool connections** — register Splunk, CrowdStrike, GitHub, Okta/Entra, Torq, ReliaQuest, or any custom system
- **Alert ingestion** — ingest alerts from any source; GitHub sync pulls live code scanning and Dependabot alerts automatically
- **Case view** — analyst summary, blast radius assessment, evidence items, and structured action plan per alert
- **Action approval** — approve or reject response actions with an audit note; all results are logged

---

## Quick start

### Frontend only (mock data, no backend needed)

```bash
cd frontend
npm install
npm run dev
# → http://localhost:5173
```

The frontend ships with seeded mock data (12 services, 6 alerts, 30-day trend). Toggle `USE_MOCK = false` in `frontend/src/lib/mockData.js` to connect to a real backend.

### Full stack (Docker)

```bash
cp .env.example .env
# Fill in .env — at minimum DB_PASSWORD, JWT_SECRET, CRYPTO_MASTER_KEY
./scripts/gen-secrets.sh   # generates the three required secrets

docker compose up
# Frontend:  http://localhost:8081
# Backend:   http://localhost:8080
# DynamoDB:  http://localhost:8000
```

### Backend only (local profile, no database)

```bash
cd backend
docker run -d -p 8000:8000 amazon/dynamodb-local
mvn spring-boot:run -Dspring-boot.run.profiles=local
# → http://localhost:8080
```

### Backend with PostgreSQL

```bash
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=postgres
```

Requires a running PostgreSQL instance. Flyway handles all schema migrations automatically on startup.

---

## Environment variables

Copy `.env.example` to `.env` and set the following. **Never commit `.env`.**

| Variable | Required | Description |
|---|---|---|
| `DB_PASSWORD` | Yes | PostgreSQL password |
| `JWT_SECRET` | Yes | Signs access tokens — must be 32+ characters |
| `CRYPTO_MASTER_KEY` | Yes | AES-256-GCM master key for encrypting webhook secrets at rest |
| `ANTHROPIC_API_KEY` | No | Enables Claude-powered risk explanations and agent recommendations |
| `CANARY_GITHUB_TOKEN` | No | GitHub PAT for commit risk analysis |
| `STRIPE_API_KEY` | No | Enables Stripe Checkout billing (leave blank for manual plan mode) |
| `STRIPE_WEBHOOK_SECRET` | No | Stripe webhook signature verification |

---

## Dashboard pages

| Route | Purpose |
|---|---|
| `/` | Fleet overview — risk gauge, active alerts, top-risk services, trend chart |
| `/services` | All services with filter, search, and sort |
| `/services/:id` | Per-service drill-down: 30-day trend, factor breakdown, 24h activity heatmap |
| `/alerts` | Alert feed with Claude-generated explanations |
| `/signals` | Integration status and extracted signal catalog |
| `/settings` | Thresholds, alert routing, factor weights |
| `/billing` | Plan management and Stripe portal |
| `/integrations` | GitHub, Jira, PagerDuty, Slack connection management |

---

## Documentation

| Doc | Contents |
|---|---|
| [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | System design, data flow, scaling notes |
| [`docs/API.md`](docs/API.md) | REST endpoints, webhook signatures, error shapes |
| [`docs/SIGNALS.md`](docs/SIGNALS.md) | Signal extraction per integration, factor mapping |
| [`docs/AUTH.md`](docs/AUTH.md) | JWT auth, refresh tokens, agent API keys |
| [`docs/BILLING.md`](docs/BILLING.md) | Stripe integration, plan limits, manual mode |
| [`docs/SECURITY.md`](docs/SECURITY.md) | Threat model, secret handling, webhook verification |
| [`docs/DEPLOY.md`](docs/DEPLOY.md) | Production deployment with Docker + Caddy |
| [`infra/README.md`](infra/README.md) | Terraform usage |

---

## License
MIT