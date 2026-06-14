# Security (Layer 5)

This layer hardens Canary for selling to security-conscious buyers — the people
most likely to probe exactly these areas.

## Secrets encrypted at rest

Per-tenant webhook signing secrets are encrypted with **AES-256-GCM** before they
touch the database (`SecretCipher`). The stored value is versioned ciphertext
(`v1:...`); the plaintext is recovered only when needed to verify an inbound
webhook signature. A database dump alone therefore exposes no usable secrets — an
attacker would also need the master key, which lives in the environment.

Config:
```bash
export CANARY_CRYPTO_MASTER_KEY="<32+ char random secret>"
```
If unset, a dev default is used and the app logs a loud warning. **Set a real key
before production.** Legacy plaintext rows (pre-encryption) are tolerated on read
and upgraded to ciphertext on the next write.

Key rotation: the `v1:` prefix reserves room for a future re-encryption routine.
Rotating the master key today means existing ciphertext can't be read, so rotate
by re-issuing secrets (the Connect tab's rotate button) rather than swapping keys
under live data.

## Audit trail

Security-relevant events are recorded append-only in `audit_log`, scoped per
tenant, with actor, action, target, outcome, IP, and timestamp. Audited actions:
- `AUTH_LOGIN` (success + failure), `AUTH_SIGNUP`, `AUTH_REFRESH`
- `INTEGRATION_CONNECT`, `INTEGRATION_DISCONNECT`, `INTEGRATION_ROTATE_SECRET`
- `BILLING_PLAN_CHANGE`

Visible in the UI under Settings → Audit Trail, and via `GET /api/v1/audit`.
Writes run in their own transaction and never break the action being audited.

## Rate limiting

A token-bucket filter (`RateLimitFilter`) limits abuse-prone endpoints:
- **Auth** (`/auth/login`, `/auth/signup`): burst 10, ~12/min sustained — blunts
  credential stuffing.
- **Webhooks** (`/webhooks/**`): burst 120, 20/s sustained — absorbs legitimate
  bursts, caps floods.

Exceeding a limit returns **HTTP 429** with a JSON message.

Scaling note: this limiter is in-process — each app instance has its own buckets.
For a multi-instance deployment behind a load balancer, move it to a shared store
(Redis token bucket, or Bucket4j with a distributed backend). For a single
instance it is effective and dependency-free.

## Refresh tokens

Access tokens (JWT) are now short-lived (1h default). A long-lived **refresh
token** (30d default) keeps users signed in:
- Stored only as a SHA-256 hash — the raw value is shown to the client once.
- **Single-use with rotation**: refreshing consumes the token and issues a new
  one. Re-use of an already-rotated token revokes the whole family for that user
  (theft detection) and forces re-login.
- The frontend refreshes transparently on a 401 and retries the request, so the
  shorter access-token lifetime is invisible in normal use.

Endpoint: `POST /api/v1/auth/refresh` (public; the refresh token is the credential).

Config:
```bash
export CANARY_JWT_TTL_SECONDS=3600          # access token
export CANARY_JWT_REFRESH_TTL_DAYS=30       # refresh token
```

## What this layer does NOT yet cover (honest list)

- **Password reset / email verification** — no email flow yet.
- **MFA / SSO (SAML, OIDC)** — enterprise buyers will eventually ask; not built.
- **Postgres row-level security** — isolation is enforced in application code and
  tested, but DB-level RLS as defense-in-depth isn't enabled.
- **SOC 2 / formal compliance** — this is process + audit, not just code. The
  audit trail and encryption are prerequisites, not the certification itself.
- **Secrets manager** — the master key is an env var, not (yet) AWS KMS / Vault.
- **Distributed rate limiting** — see the scaling note above.

These are the honest next steps when a buyer's security review escalates; none are
blockers to a pilot with a design partner.
