# Persistence & Multi-Tenancy (Layer 1)

Canary runs in two storage modes, selected by Spring profile:

| Profile    | Storage            | Use case                                  |
|------------|--------------------|-------------------------------------------|
| `local`    | In-memory          | Demos, quick local runs (data is ephemeral) |
| `postgres` | PostgreSQL + JPA   | Real persistence, survives restarts       |

## Running on Postgres

1. Start Postgres:
   ```bash
   docker compose -f docker-compose.postgres.yml up -d
   ```
2. Run the backend with the postgres profile:
   ```bash
   cd backend
   mvn spring-boot:run -Dspring-boot.run.profiles=postgres
   ```

On first boot, Flyway creates the schema (`V1__initial_schema.sql`) and the
bootstrap seeds a `demo` tenant with 12 services + 30 days of history + dev
webhook secrets. On subsequent boots it detects the existing tenant and skips
seeding — **your data persists.**

Connection defaults (override with env vars):
```
CANARY_DB_URL=jdbc:postgresql://localhost:5432/canary
CANARY_DB_USER=canary
CANARY_DB_PASSWORD=canary
```

## Schema

Seven tables, all owned by a tenant:

- `tenant` — the customer organization (root of the tenancy model)
- `service` — tracked services, PK `(tenant_id, service_id)`
- `signal` — normalized events, JSONB metadata, indexed by `(tenant_id, service_id, timestamp)`
- `risk_score` — score snapshots, JSONB factor breakdown
- `alert` — generated alerts, indexed for open/recent queries
- `service_mapping` — external id → service id
- `tenant_secret` — per-tenant webhook secrets

Schema is owned by Flyway migrations in `backend/src/main/resources/db/migration`.
Hibernate is set to `validate` — it never modifies the schema, only checks the
entities match.

## Tenant isolation — the core guarantee

Every repository finder is scoped by `tenantId`. There is intentionally **no
method anywhere that returns rows across tenants.** Two services in different
tenants can share the same `service_id` and still never leak into each other's
queries.

This is enforced at the data layer (not just the API layer) and verified by
`TenantIsolationTest`, which fails loudly if anyone introduces an unscoped query.

The API layer reads the tenant from the `X-Tenant-Id` header today; Layer 2
(auth) will replace that with a tenant id derived from a verified JWT, so the
client can never assert a tenant it doesn't belong to.

## Known gaps (tracked for later layers)

- **Secrets in plaintext** — `tenant_secret.secret` is not yet encrypted at rest.
  Layer 5 moves these to encrypted storage or a secrets manager.
- **No row-level security** — isolation is enforced in application code, not via
  Postgres RLS. RLS is a defense-in-depth add for later.
- **Auth not wired** — `X-Tenant-Id` is currently trusted from the client. Layer 2
  fixes this.
