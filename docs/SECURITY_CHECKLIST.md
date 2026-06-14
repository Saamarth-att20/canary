# Canary — Pre-Launch Security Status

Honest status of each pre-launch item against the actual codebase. "Done" means
implemented and present in source; it does NOT mean tested in production — that
requires a real deploy + the verification steps noted.

## Verify on the running app (not just in code)
The most important security step is missing from every checklist: **run it.** A
code audit describes design, not behavior. After deploying (see DEPLOY.md):
- [ ] Open browser DevTools → Console on the live site. Look for CSP violations.
      If styles break, the CSP needs adjusting; if clean, consider tightening it.
- [ ] Confirm login → token works, and a logged-out user is bounced to /login.
- [ ] Confirm `https://` works and `http://` redirects to it (Caddy auto).

## 01 — Legal & Privacy  (YOUR action, not code)
- [ ] **Privacy policy** — NOT present. You handle other companies' engineering
      signals (GitHub/Jira/etc.), so this is real. Generate one, then read it and
      make it match what Canary actually stores (see DEPLOY/PERSISTENCE docs).
- [ ] **Know where data lives** — you DO know: PostgreSQL on your VPS, the region
      you chose at server creation. Write that down for the "where is my data?" question.
- [ ] **GDPR / data deletion** — no self-serve deletion yet. For a pilot with a
      named design partner under contract, a manual "delete tenant" is acceptable;
      automate before broad launch.
- [ ] **Terms of service** — NOT present. Protects YOU. Add before a paying customer.
- [ ] **Don't collect what you don't need** — DONE by design: Canary ingests
      behavioral signals, not message bodies or source code.

## 02 — Security Basics
- [x] **SQL injection** — Mitigated. All DB access is via JPA/Spring Data with
      parameterized queries; no string-concatenated SQL exists (verified by grep).
- [x] **Security headers** — DONE at Caddy: HSTS, X-Frame-Options, X-Content-Type-
      Options, Referrer-Policy, Content-Security-Policy, Permissions-Policy.
- [~] **XSS** — Low risk: React escapes rendered values by default and there's no
      `dangerouslySetInnerHTML` in the app. Verify after deploy; don't add raw HTML
      injection later.
- [x] **Auth / session handling** — DONE: short-lived JWT, refresh-token rotation,
      BCrypt, tenant from verified token, 401 → re-auth. (Layer 2 + 5.)
- [x] **Broken access control** — Tenant isolation enforced at the data layer and
      tested (TenantIsolationTest). Every query is tenant-scoped.

## 03 — Secrets & API Keys
- [x] **.env in .gitignore** — DONE. (Also check `git log` history if you ever
      committed one before: `git log --all --full-history -- .env`.)
- [x] **No keys in frontend** — DONE: verified no secrets in client code; API base
      is a relative path; third-party keys (Stripe/Anthropic) live server-side only.
- [x] **No sensitive data in API responses** — DONE: controllers return DTOs/maps;
      password hashes and raw secrets never leave the server.
- [x] **Secrets out of logs/errors** — DONE: catch-all returns a generic 500 + error
      id; full traces are logged server-side only, not sent to clients.
- [x] **Keys server-side** — DONE. Webhook secrets are additionally AES-256-GCM
      encrypted at rest (Layer 5).

## 04 — Abuse Prevention
- [x] **Rate limiting** — DONE for auth + webhooks (RateLimitFilter). NOTE: in-memory,
      single-instance; needs Redis if you scale out (see SECURITY.md).
- [ ] **Spend cap on paid APIs** — ACTION: the Anthropic API is OFF by default. If
      you enable it (CANARY_ANTHROPIC_ENABLED=true), set a hard monthly spend limit
      in the Anthropic console BEFORE enabling. Same for Stripe (test mode first).
- [~] **Input validation** — Partial. Auth enforces email/password rules; integration
      mapping validates non-blank + known service. Add length/format caps on free-text
      fields before broad launch; for a pilot this is adequate.
- [ ] **Bot protection (CAPTCHA)** — NOT present. Premature for a pilot with named
      prospects behind a known URL. Add before public/open signup.
- [x] **Rate limit on signup/login** — DONE (AUTH_LIMIT in RateLimitFilter).

## CSRF — not applicable (know why)
Canary authenticates with a Bearer token in the Authorization header, not a cookie
session. CSRF attacks ride cookies the browser sends automatically; they cannot set
an Authorization header cross-origin. Spring Security's CSRF is intentionally
disabled for this (correct) reason. No action needed.

## Priority order for YOUR pilot
1. Deploy + run the live verification block above. (Nothing else counts until it runs.)
2. Privacy policy + terms of service — you're handling a customer's data.
3. Set the Anthropic/Stripe spend caps IF you enable those.
4. Everything else (CAPTCHA, deeper input validation, automated GDPR deletion)
   is post-pilot, pre-broad-launch.
