# Tasks

## 1. Backend: direct printing switch

- [x] 1.1 Add `pos.printing.direct` (env `POS_PRINTING_DIRECT`, default `true`); with `false` do not create `PrintScheduler` and `PrinterStatusMonitor` (design D5); verify with a test that sending an order leaves its print jobs `pending` and no `EposClient` call happens
- [x] 1.2 With direct printing off, test print and printer search return `409` "Printing needs a device in the restaurant" without contacting any address; verify with controller tests for both endpoints (coordinate with change `add-printer-discovery`)
- [x] 1.3 Expose `directPrinting` to admins (settings or printers list) and update `docs/api/openapi.json`; verify `OpenApiTest` passes and the field is present for both values

## 2. Backend: hardening and business name

- [x] 2.1 Add the per-address limit to `AuthService` (20 failed logins in 15 minutes → reject for 15 minutes, successful logins not counted, client address from the proxy header only when configured, design D7); verify with tests for all scenarios of the modified "Brute-force protection" requirement using the test clock
- [x] 2.2 Add unauthenticated `GET /installation` returning only `businessName` (fallback: `POS_BUSINESS_CODE` env, else empty); permit it in `SecurityConfig`; verify with a test without session and an assertion that no other fields are returned
- [x] 2.3 Make the API description switchable by env (`springdoc.api-docs.enabled`) (design D8); verify a test with it off gets `401/404` without session while `OpenApiTest` still generates the document

## 3. App: business code

- [x] 3.1 Add `POS_CLOUD_DOMAIN` define and a business store (`shared_preferences`); make the `ApiClient` base URL settable; choose fixed URL, stored code or code screen at start (design D6); verify with unit tests for the three start paths
- [x] 3.2 Build the business code screen: normalise input, fetch `/installation`, confirm dialog with business name, messages for not found, not available (`503`) and no connection; verify with widget tests against a fake backend for each scenario of "Confirm the business before connecting"
- [x] 3.3 Show the business name and "Change business" on the login screen; changing logs out, clears token and code; verify with a widget test that the old session is gone and the code screen appears
- [x] 3.4 Printers screen: with `directPrinting: false` show "Printing needs a device in the restaurant" and hide "Find printers" and "Test print"; verify with widget tests
- [x] 3.5 Verify `flutter analyze` and `flutter test` pass and a web build with `API_BASE_URL=/api` shows no code screen

## 4. Hosted deployment

- [x] 4.1 Create `deploy/cloud/` with base `compose.yml` (caddy, postgres, backup), `.env.example` (`POS_CLOUD_DOMAIN`, ACME email, backup bucket settings), base `Caddyfile` importing `Caddyfile.tenants`, and a static "not available" page; verify `docker compose config` succeeds with an empty registry
- [x] 4.2 Write `deploy/cloud/tenant.sh` `create` and `list`: validate code (3–30 chars, `[a-z][a-z0-9-]*`, unique, not previously used), create role and database with rights only on it, write `tenants/<code>.env`, generate `compose.tenants.yml` and `Caddyfile.tenants`, start backend with `POS_PRINTING_DIRECT=false` and api-docs off, wait for health, set business name, print the one-time PIN (design D2); verify by creating two businesses locally and checking health, PIN login, and that role `pos_baeren` cannot connect to `pos_sonne`
- [x] 4.3 Add `suspend`/`resume` (site block with "not available" page and `503` for `/api/*`, backend stopped, data kept); verify locally that the app's code check reports "not available" and data is intact after resume
- [x] 4.4 Add `update-all` (build images once, restart backends one by one, wait for health, report failures, non-zero exit); verify locally by breaking one business's database password and checking the report and that the other business runs
- [x] 4.5 Extend the backup to loop over the registry (per-business `pg_dump` + image tar, upload with `rclone` to the bucket, retention, continue on failure) and add `backup [<code>]` and `restore <code> <stamp>` (only that business stopped, `pg_restore --no-owner`, stop at first error) (design D9); verify locally with a bucket stand-in (e.g. MinIO): back up both, change data in one, restore it, the other unchanged
- [ ] 4.6 Add a CI job that runs `tenant.sh create` for two businesses in Docker and checks both health endpoints over HTTPS (Caddy internal CA in CI) and separation; verify the job passes on a pull request
- [x] 4.7 Write `docs/cloud-operations.md` (server, DNS wildcard record, `.env`, each `tenant.sh` command, backups and restore, moving an on-site business with `restore`, store app build with `POS_CLOUD_DOMAIN`, note that printing needs `app-print-bridge`); mark `docs/operations.md` and `docs/printing.md` as on-site setup and link the new doc from `README.md`; verify every documented command was run in 4.2–4.5

## 5. Integration check

- [ ] 5.1 On a real Infomaniak server with a test domain: create a business, open it in a phone browser without certificate warning, connect an Android store build by code, log in, send an order (ticket stays queued), take and restore a backup; verify each step against `docs/cloud-operations.md` and note deviations
