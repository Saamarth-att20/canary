# Integration Management (Layer 3)

Self-service connection of signal sources — the onboarding flow that turns
"edit a config file" into "click Connect, paste a URL."

Available under the **postgres** profile (needs persistence + auth). Reach it at
**Connect** in the sidebar. The local demo profile pre-wires integrations and
hides this tab.

## What a customer does

1. Sidebar → **Connect**.
2. Under "Add integration", click a source (GitHub, Jira, PagerDuty, Slack).
3. A dialog reveals a **unique webhook URL** and a **signing secret** (shown once).
4. Paste both into the source platform's webhook settings.
5. Add **service mappings** so incoming events route to the right service
   (e.g. `demo-org/payments-api` → the `payments-api` service).
6. Events start flowing; the integration card shows "last event Xm ago" and a
   running count.

## API

All endpoints require a valid JWT; the tenant comes from the token.

| Method | Path | Purpose |
|--------|------|---------|
| GET    | `/api/v1/integrations` | List connected sources + health (no secrets) |
| POST   | `/api/v1/integrations` | Connect a source; returns the webhook URL + secret once |
| POST   | `/api/v1/integrations/{source}/rotate-secret` | Generate a fresh secret |
| DELETE | `/api/v1/integrations/{source}` | Disconnect |
| GET    | `/api/v1/integrations/mappings` | List external-id → service mappings |
| POST   | `/api/v1/integrations/mappings` | Add a mapping |
| DELETE | `/api/v1/integrations/mappings?source=&externalId=` | Remove a mapping |

## Secrets

- Generated with a CSPRNG: 32 bytes, URL-safe base64.
- Returned only at create/rotate time — list responses never include them.
- Stored per (tenant, source) in `tenant_secret` and used by `WebhookVerifier`
  to validate inbound webhook signatures.
- Rotating a secret invalidates the old one immediately. The customer must update
  the source platform with the new value.

## Health tracking

Each ingested webhook bumps the integration's `last_event_at` and `event_count`
(via `IntegrationActivityRecorder`). This drives the connection-health display.
A webhook for a source that was never formally connected is still ingested — it
just doesn't update a health row.

## Configuration

The webhook URL shown to customers is built from:
```
canary.public-base-url   (default http://localhost:8080)
```
Set this to your real public hostname in production so the generated URLs are
reachable by the external platforms.

## Known gaps (later layers)

- **OAuth** for GitHub/Slack isn't wired yet — connection is webhook + manual
  secret paste for every source. OAuth would auto-register the webhook and skip
  the copy-paste. (Webhook-only is the right fit for Jira/PagerDuty/Torq anyway.)
- **Secret encryption at rest** — still plaintext in `tenant_secret` (Layer 5).
- **Auto-discovery of services** — mappings are entered manually; a future
  version could suggest them from observed repo/project/channel names.
