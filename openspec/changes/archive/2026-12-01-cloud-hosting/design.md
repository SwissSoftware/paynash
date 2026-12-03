# Design

## Context

- Today one installation = one `deploy/docker-compose.yml` on a LAN server: Caddy (HTTPS with `POS_TLS=internal` or own certificate, serves the Flutter web build, proxies `/api/*` to the backend), backend, PostgreSQL, daily backup container (`deploy/backup/backup.sh`, `restore.sh`).
- The backend is strictly single-business: `installation_settings` has exactly one row (`id = 1`), all 22 tables and ~240 SQL statements have no business column. This stays so (decision of the exploration: one installation per business, not one shared database).
- The web build uses `API_BASE_URL=/api` (same origin). Mobile builds get `API_BASE_URL` and optionally `POS_ROOT_CA` at build time (`app/lib/config.dart`, `app/lib/net/site_trust.dart`).
- The backend sends tickets itself: `PrintScheduler` (already switchable with `pos.printing.worker-enabled`), `PrinterStatusMonitor`, test print and `POST /admin/printers/discover` (change `add-printer-discovery`, in progress) all reach LAN addresses.
- Login protection is per account only (`AuthService`: 5 failures → 5 min lock). PINs have 4 to 8 digits.
- `/v3/api-docs/**` is public (`SecurityConfig`).

## Goals / Non-Goals

**Goals:**
- Run any number of businesses (target: up to ~20 per server) on one Infomaniak server with minimal code change.
- One command per operator task: create, list, update all, suspend/resume, back up, restore.
- Store app that works for every business without a build per business.
- Keep on-site installations working unchanged.

**Non-Goals:**
- Licence check, billing, self-registration.
- Printing from the restaurant through the app (`app-print-bridge`).
- Several servers, automatic scaling, high availability. One server with backups is enough for the start.
- A shared database or a business column in the schema.

## Decisions

### D1: One backend container and one database per business on a shared server

```
  Infomaniak server (VPS, Docker)
  +-------------------------------------------------------------+
  |  caddy (ports 80/443, Let's Encrypt per subdomain)          |
  |    baeren.<domain>  /api/* --> backend-baeren:8081          |
  |                     /*     --> shared web build (/srv)      |
  |    sonne.<domain>   /api/* --> backend-sonne:8081           |
  |                                    |                         |
  |  postgres (one server)  <----------+                         |
  |    DB pos_baeren (role pos_baeren), DB pos_sonne (pos_sonne) |
  |  volumes: images-baeren, images-sonne                        |
  |  backup (loops over all businesses)                          |
  +-------------------------------------------------------------+
```

- Each business: its own database **and its own database role** with rights only on its database, its own image volume, its own backend container from the same image. Separation is enforced by PostgreSQL rights, not by application code.
- One PostgreSQL server for all: lower memory than one per business; restore and backup still per database.
- Backends get a memory limit (e.g. 512 MB container, `MaxRAMPercentage=75`). ~20 businesses fit on a 16 GB server.
- *Alternatives:* one compose project per business including its own PostgreSQL (simpler but ~2× memory, more containers); one backend for all with a routing data source (fewer processes, but print scheduler, monitor, Flyway and image store would have to become business-aware). Kept as the later path when there are many businesses.

### D2: Tenant registry as a file, compose generated from it

- `deploy/cloud/tenants/<code>.env` holds per business: code, display name, database password, state (`active`/`suspended`). It is the single source of truth.
- `deploy/cloud/tenant.sh` (POSIX shell, like the existing backup scripts) generates `compose.tenants.yml` (one backend service + volume per business) and `Caddyfile.tenants` (one site block per business) from the registry and runs `docker compose up -d`.
- Commands: `create <code> "<name>"`, `list`, `update-all`, `suspend <code>`, `resume <code>`, `backup [<code>]`, `restore <code> <stamp>`. No `delete` in this change: removing data is done by hand after the backups are no longer needed, so a code cannot be reused by accident (spec: business codes).
- `create`: validate code, create role and database, write registry file, regenerate, start backend, wait for `/health`, set the business name in `installation_settings` through the database, read the one-time PIN from the backend log (as `InitialAdminSeeder` writes it today) and print it.
- `update-all`: `git pull`, build the backend and web images once, then restart backends one after another, waiting for health each; collect failures and exit non-zero with their codes. Flyway migrates each database at start, as today.
- *Alternative:* Kubernetes/Helm or a control-plane service. Too heavy for the start; the registry format allows moving later.

### D3: Certificates per subdomain via HTTP-01, wildcard DNS record

- DNS: `*.<domain>` A/AAAA → server. Caddy gets a Let's Encrypt certificate per site block automatically (HTTP-01). No DNS API credentials on the server.
- Unknown subdomains have no site block, so Caddy does not answer them with a certificate (spec: unknown subdomain). No on-demand TLS, so nobody can trigger certificate requests for random names.
- Suspended businesses get a site block that answers every request with a static "not available" page and `503` for `/api/*`.
- *Alternative:* wildcard certificate via DNS-01 (needs a Caddy build with the Infomaniak DNS plugin and an API token on the server). Only needed if Let's Encrypt rate limits become a problem (50 certificates per registered domain per week is far away).

### D4: One web build for all businesses

The web image is built once with `API_BASE_URL=/api`, as today. Each site block serves it and proxies `/api/*` to its own backend, so the web app always talks to the business it was opened from. Nothing in the web build knows the business.

### D5: Hosted vs. on-site printing is a backend setting

- New property `pos.printing.direct` (env `POS_PRINTING_DIRECT`, default `true`). Hosted backends run with `false`.
- With `false`: `PrintScheduler` and `PrinterStatusMonitor` beans are not created; test print and printer search return a problem response (`409`, "Printing needs a device in the restaurant") instead of contacting any address. Jobs are still created by `TicketPrinting` and stay `pending`, so `app-print-bridge` can take them over.
- `GET /settings` (or the printers list) exposes `directPrinting: false`, so the app can show the hint on the Printers screen and hide "Find printers".
- This also prevents the hosted server from being used to reach arbitrary addresses through printer configuration (server-side request forgery).
- *Alternative:* keep the worker and let it fail. Rejected: tickets would turn "unclear"/"failed" and the server would send requests to private addresses in the hosting network.

### D6: Business code in the app

- New build define `POS_CLOUD_DOMAIN` (e.g. `paynesh.ch`). Store builds set it and leave `API_BASE_URL` empty; on-site builds set `API_BASE_URL` as today. Web: `API_BASE_URL=/api`.
- At start: if `API_BASE_URL` is set → use it (no code). Otherwise read the stored code; if none → business code screen. Base URL = `https://<code>.<POS_CLOUD_DOMAIN>/api`.
- Code check: `GET /api/installation` (new, unauthenticated) → `{"businessName": "..."}` from `installation_settings.business_name`, falling back to the code. DNS failure or no site → "Business code not found"; `503` → "not available"; no network → "No connection".
- The code is stored with `shared_preferences` (not secret); the session token stays in `TokenStore`. Changing the business calls logout (best effort), clears the token and the code.
- `ApiClient.baseUrl` becomes settable after start (the client is created in `main.dart` today with a constant).
- `POS_ROOT_CA` stays for on-site builds; store builds never set it.

### D7: Per-address login limit in the backend

- In-memory counter per client address in `AuthService` (sliding 15-minute window, 20 failures → block 15 minutes). Each business has its own backend, so counters are per business, which is what we want. Lost on restart — acceptable.
- Client address: the backend runs behind Caddy only. Caddy sets `X-Forwarded-For` and, without `trusted_proxies`, does not pass on a client-supplied value. The backend uses the header only when `server.forward-headers-strategy` is set for the hosted setup (and the request comes from the proxy network), otherwise `getRemoteAddr()`. Same source as `DiscoveryNetwork` uses today.
- *Alternative:* `rate_limit` in Caddy. Needs a non-standard Caddy build and cannot distinguish failed from successful logins.

### D8: API description closed on hosted installations

`springdoc.api-docs.enabled=false` for hosted backends (env). `OpenApiTest` keeps generating `docs/api/openapi.json` with the default profile.

### D9: Backups off the server

The backup container loops over the registry: `pg_dump` per database with its own role, tar of each image volume, files named `<code>/paynesh-<code>-<stamp>.*`. Target: an S3-compatible bucket (Infomaniak Swiss Backup or Object Storage) via `rclone`, keep `POS_BACKUP_KEEP_DAYS`. One failing business is logged ("BACKUP FAILED <code>") and the loop continues. Restore downloads the pair, stops only that backend, restores into its database and volume (same stop-at-first-error behaviour as today's `restore.sh`), starts it again.

## Risks / Trade-offs

- [All businesses on one server: a server failure stops everyone] → Daily off-server backups and a documented rebuild procedure; a second server is a later step.
- [The restaurant's waiters share one public address behind NAT; the address limit could block them] → Only failed logins count, threshold 20 in 15 minutes; per-account lock stays the main protection; the block is logged so the operator can see it.
- [4-digit PINs are weak on the internet] → Account and address limits make guessing slow; a longer minimum PIN for admins can follow with licensing/hardening, not in this change.
- [Hosted installations cannot print until `app-print-bridge`] → Stated in the proposal and docs; restaurants go live only after that change. Salon-only use without printers works.
- [Memory grows linearly with businesses] → Container memory limits; move to D1's alternative (one backend, many databases) when needed.
- [Shell script grows complex] → Keep commands small, idempotent and tested in CI with a throwaway Docker setup (generate + start two businesses + health checks).
- [Let's Encrypt or DNS misconfiguration blocks a new business] → `create` waits for a valid HTTPS health answer and reports the Caddy log on failure.

## Migration Plan

1. Rent the server, point `*.<domain>` to it, install Docker; set up the backup bucket.
2. Deploy `deploy/cloud`, create a test business, run the checks from `docs/cloud-operations.md`.
3. Publish the store app with `POS_CLOUD_DOMAIN`.
4. Moving an existing on-site business: take a backup on-site, `tenant.sh create`, `tenant.sh restore <code>` with that dump (same format), switch devices to the store app. Printing for it starts with `app-print-bridge`.
5. Rollback: on-site installation keeps running until the business has switched; hosted backends can be pinned to a previous image tag.
