# Billing & Plans (Layer 4)

Canary has a three-tier plan model with limits enforced at the point of action,
and Stripe wired as an optional payment rail.

## Plans

| Plan | Price | Services | Integrations | History |
|------|-------|----------|--------------|---------|
| Free | $0 | 3 | 1 | 7 days |
| Pro | $99/mo | 50 | 4 | 90 days |
| Enterprise | $499/mo | unlimited | unlimited | 365 days |

Limits live in `billing/Plan.java`. Adjust freely — they're enforced from there.

## Two billing modes

Chosen automatically by whether a Stripe API key is configured:

- **Manual mode** (no key) — the default. Switching plans applies immediately,
  no payment is processed. This keeps the entire flow demonstrable without a
  Stripe account, exactly like the local profile keeps auth working without users.
- **Stripe mode** (key set) — switching to a paid plan creates a real Stripe
  Checkout Session and redirects there; the plan flips when Stripe sends the
  subscription webhook.

## How limits are enforced

`PlanLimitService` is called before the limited action:
- Connecting a new integration → `checkCanAddIntegration`
- (Hook in place for service creation → `checkCanAddService`)

Exceeding a limit throws `PlanLimitException` → **HTTP 402 Payment Required**. The
frontend surfaces the message ("Your Pro plan allows 4 integrations. Upgrade to
connect more.") so the user knows to upgrade.

The demo tenant is seeded on **Pro** with exactly 4 integrations connected — i.e.
sitting right at its limit. Try connecting a 5th in the Connect tab to see the
402 in action. New signups start on **Free**.

## Enabling Stripe (test mode)

1. Create a Stripe account, switch to **Test mode**.
2. Create two recurring Prices and copy their ids into `billing/Plan.java`
   (`stripePriceId` for PRO and ENTERPRISE).
3. Set environment variables before starting the backend:
   ```bash
   export CANARY_STRIPE_API_KEY=sk_test_...
   export CANARY_STRIPE_WEBHOOK_SECRET=whsec_...
   export CANARY_PUBLIC_BASE_URL=https://your-host   # for redirect + webhook URLs
   ```
4. Point a Stripe webhook at `POST /api/v1/billing/webhook` for the events:
   `customer.subscription.created`, `.updated`, `.deleted`.
   Locally, use the Stripe CLI: `stripe listen --forward-to localhost:8080/api/v1/billing/webhook`.
5. Test with Stripe's card `4242 4242 4242 4242`, any future expiry/CVC.

The webhook is signature-verified — unsigned/forged payloads are rejected.

## What going LIVE actually requires (the honest part)

Test mode proves the flow, but charging real customers needs real-world setup that
isn't code:

- A registered business entity + bank account connected to Stripe
- Completing Stripe's live-mode activation (identity + business details)
- Tax handling (Stripe Tax or your own)
- Live API keys + a live webhook endpoint on a real domain with HTTPS
- A terms-of-service and refund policy customers agree to

None of these are blockers to demoing the product or onboarding a design-partner
on a manual/Free plan — but you can't take a real dollar until they're done.

## API

| Method | Path | Auth | Purpose |
|--------|------|------|---------|
| GET  | `/api/v1/billing/status` | bearer | Current plan, usage vs limits, available plans |
| POST | `/api/v1/billing/checkout` | bearer | Start a plan switch (Stripe URL or manual apply) |
| POST | `/api/v1/billing/webhook` | Stripe sig | Stripe event receiver (public, signature-verified) |

## Known gaps (later)

- No proration handling beyond what Stripe does by default.
- No usage-based/metered billing — flat monthly tiers only.
- No in-app invoice history (Stripe's customer portal covers this; not yet linked).
- Service-creation limit is wired but services are currently seeded, not user-created,
  so it's latent until a "create service" UI exists.
