# Deploying Canary (production)

Goal: a real URL (`https://canary.yourdomain.com`) a prospect can reach, sign up
on, and see their own data — with HTTPS, persistence, and the security layer on.

The stack runs on a single small Linux server with Docker. Caddy handles HTTPS
automatically. Total cost: a ~$6/mo VPS + a domain.

---

## What you need first

1. **A server** — any VPS with 2 GB+ RAM (Hetzner CX22, DigitalOcean, Linode, etc.).
   Ubuntu 22.04/24.04. The Maven build is memory-hungry; 2 GB is the floor, 4 GB is comfortable.
2. **A domain** — and access to its DNS.
3. **Docker + Compose** on the server:
   ```bash
   curl -fsSL https://get.docker.com | sh
   ```

---

## Step 1 — Point DNS at the server

Create an **A record** for your subdomain → the server's public IP:

```
canary.yourdomain.com.   A   203.0.113.10
```

Wait for it to resolve (`ping canary.yourdomain.com` shows the right IP). Caddy
can't get a TLS certificate until this works.

## Step 2 — Get the code on the server

```bash
git clone <your-repo>  canary     # or scp the project up
cd canary
```

## Step 3 — Configure secrets

```bash
cp .env.example .env
./scripts/gen-secrets.sh          # prints DB_PASSWORD, JWT_SECRET, CRYPTO_MASTER_KEY
```

Paste those three values into `.env`, then set `DOMAIN` and `TLS_EMAIL`. Leave
Stripe blank for now (manual billing mode). Leave `SEED_DEMO_DATA=false` so your
prospect gets a clean instance.

Store the three generated secrets in a password manager. **`CRYPTO_MASTER_KEY`
especially** — lose it and the encrypted webhook secrets can't be decrypted.

## Step 4 — Launch

```bash
docker compose -f docker-compose.prod.yml up -d --build
```

First build takes a few minutes (compiles the backend, builds the frontend).
Watch the backend come up and run its migrations:

```bash
docker compose -f docker-compose.prod.yml logs -f backend
```

Look for `Started CanaryApplication`. Caddy will fetch a TLS cert within a few
seconds of the domain resolving.

## Step 5 — Verify

- Visit `https://canary.yourdomain.com` → you should see the login screen on HTTPS.
- Health check: `curl https://canary.yourdomain.com/api/v1/health` → `{"status":"UP"}`.

## Step 6 — Onboard your prospect

1. They go to the URL and click **Create one** to sign up — this creates their
   own isolated org (tenant) and admin account.
2. They land on an empty dashboard (no fake data).
3. **Connect** tab → connect GitHub (or whichever source) → copy the webhook URL
   + secret into their tool.
4. Add service mappings so their repos/projects map to services.
5. Signals start flowing; scores compute on the schedule.
6. To put them on a paid tier without payment friction (manual mode), see below.

---

## Putting a prospect on a plan (manual billing)

With Stripe unset, billing is manual — you grant plans directly. Easiest is a
quick SQL update on the server:

```bash
docker compose -f docker-compose.prod.yml exec postgres \
  psql -U canary -d canary \
  -c "UPDATE subscription SET plan='ENTERPRISE', status='ACTIVE' WHERE tenant_id='<their-tenant-id>';"
```

Find their tenant id in the same table (`SELECT tenant_id, plan FROM subscription;`).
This removes all limits for the pilot, no card required.

---

## Operations

**Update to a new version:**
```bash
git pull
docker compose -f docker-compose.prod.yml up -d --build
```
Flyway runs any new migrations automatically on backend start.

**Back up the database** (do this before every update, and on a schedule):
```bash
docker compose -f docker-compose.prod.yml exec postgres \
  pg_dump -U canary canary | gzip > backup-$(date +%F).sql.gz
```

**Logs:** `docker compose -f docker-compose.prod.yml logs -f [backend|caddy]`

**Restart:** `docker compose -f docker-compose.prod.yml restart backend`

---

## Go-live security checklist

Before a prospect's real data goes in:

- [ ] `JWT_SECRET`, `CRYPTO_MASTER_KEY`, `DB_PASSWORD` are strong and unique (from `gen-secrets.sh`, not the dev defaults).
- [ ] `.env` is **not** committed to git (it's in `.gitignore`).
- [ ] `SEED_DEMO_DATA=false` (no fake tenant on a customer instance).
- [ ] HTTPS works and HTTP redirects to it (Caddy does this automatically).
- [ ] Postgres is **not** exposed publicly — in prod compose it has no host port; confirm with `docker compose -f docker-compose.prod.yml ps` (only Caddy publishes 80/443).
- [ ] Server firewall allows only 22, 80, 443 (`ufw allow 22,80,443/tcp`).
- [ ] A database backup runs on a schedule (cron the `pg_dump` above).
- [ ] You can articulate, honestly, what data you store and how it's protected (see `docs/SECURITY.md`) — your prospect's security team will ask.

## Honest limitations at this scale

- **Single host** = single point of failure. Fine for a pilot; not HA. If the box
  dies, you restore from backup. For multiple paying customers you'd move Postgres
  to a managed service (RDS, etc.) and run the app on more than one instance.
- **Rate limiting is per-instance** (in-memory) — correct on one host, needs Redis
  if you scale out (see `docs/SECURITY.md`).
- **No automated backups out of the box** — you must set up the cron job above.
- This is a solid pilot deployment, not yet a multi-tenant SaaS run at scale. That's
  the right thing to have right now.
