# Authentication & Authorization (Layer 2)

Canary uses stateless JWT authentication. Every request to a protected endpoint
carries a signed bearer token; the tenant a request may touch is read from that
token, never from a client-supplied value.

## Two modes (by profile)

| Profile    | Auth        | Login required? |
|------------|-------------|-----------------|
| `local`    | Disabled    | No — auth-free demo, synthesizes a demo session |
| `postgres` | Enforced    | Yes — real signup/login against the user table |

The frontend discovers which mode it's in by calling the public `GET /api/v1/config`
endpoint (`authRequired: true|false`) on load, so the same build works against both.

## Endpoints

| Method | Path                  | Auth   | Purpose |
|--------|-----------------------|--------|---------|
| POST   | `/api/v1/auth/signup` | public | Create a new organization + admin user, returns a token |
| POST   | `/api/v1/auth/login`  | public | Exchange email/password for a token |
| GET    | `/api/v1/auth/me`     | bearer | Current identity (used by the frontend on load) |
| GET    | `/api/v1/config`      | public | `{ authRequired }` capability probe |
| *      | `/api/v1/webhooks/**` | HMAC   | Authenticated by per-source signature, not JWT |
| *      | everything else       | bearer | Requires a valid token |

## Demo login (postgres profile)

The bootstrap seeds a demo account attached to the demo tenant (the one with the
12 seeded services):

```
email:    demo@canary.dev
password: demo12345
```

Sign in with those to see the seeded data. Or click "Create one" to sign up a
brand-new organization with its own isolated, empty workspace — a clean way to
demonstrate multi-tenancy.

## How tenant isolation is enforced end-to-end

1. On login, the server issues a JWT containing `sub` (user id), `tenantId`, and `role`, signed with HS256.
2. Every API request carries it as `Authorization: Bearer <token>`.
3. `JwtAuthFilter` verifies the signature and expiry, then puts an `AuthPrincipal` in the security context.
4. Controllers read the tenant via `@AuthenticationPrincipal AuthPrincipal` — **the tenant id comes from the signed token**, so a client cannot ask for another tenant's data by changing a header.
5. The data layer (Layer 1) scopes every query by that tenant id.

The cross-tenant forgery guard is tested in `JwtServiceTest`: a token signed with
a different key is rejected, so you can't mint your own token for someone else's tenant.

## Security choices

- **Passwords**: BCrypt (via `BCryptPasswordEncoder`). Never stored or logged in plaintext.
- **Login errors**: identical message whether the email is unknown or the password is wrong — no account enumeration.
- **Password policy**: minimum 8 characters (validated server-side).
- **Sessions**: none. Fully stateless; every request self-authenticates.
- **Token TTL**: 24h default (`canary.jwt.ttl-seconds`).

## Required production config

Set a strong signing secret (≥32 chars). The default is for local dev only:

```bash
export CANARY_JWT_SECRET="<a long random secret, 32+ chars>"
export CANARY_JWT_TTL_SECONDS=86400
```

## Known gaps (later layers)

- No refresh tokens yet — when the JWT expires the user logs in again.
- No password reset / email verification flow.
- No "invite a teammate into my tenant" — signup always creates a new tenant. Inviting additional users is a planned addition.
- Token revocation is time-based only (expiry); no server-side denylist yet.
