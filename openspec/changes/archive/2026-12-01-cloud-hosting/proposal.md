# Proposal

## Why

paynesh is to be offered to other businesses as a licensed product, and self-ordering needs a backend that guests' phones and payment providers can reach from the internet. Today paynesh only runs on a server inside the restaurant's LAN with its own certificate authority, so every installation needs local hardware, router setup and certificates on every device. Running each business's installation on a hosted server removes that and is the base for `app-print-bridge` and `self-ordering`.

## What Changes

- **Hosted installations**: one installation per business on a shared server at Infomaniak. Each business gets its own subdomain (e.g. `baeren.<domain>`), its own backend process, its own database on a shared PostgreSQL server, and its own image storage. The backend code stays single-business.
- **Public HTTPS**: every subdomain gets a publicly trusted certificate automatically; no device needs a root certificate.
- **Provisioning script**: the operator creates, lists, updates, suspends and restores businesses with one script. Creating a business sets up subdomain, database, backend and the first admin and prints the one-time admin PIN.
- **Backups per business**: daily backup of each business's database and images to storage outside the server; one business can be restored without affecting the others.
- **Business code in the app**: the Android/iOS app from the store asks for a business code at first start (e.g. `baeren`), checks it and shows the business name, and then connects to that business. The code can be changed from the login screen, which ends the session. The web app opened at a subdomain needs no code.
- **On-site stays supported**: the LAN server with its own certificate and the app builds with a fixed backend URL keep working unchanged.
- **No direct printing from the hosted server**: a hosted installation does not send tickets to printer addresses and does not search networks for printers; tickets stay queued until a device in the restaurant prints them (change `app-print-bridge`). **Until that change is done, hosted installations cannot print.**
- **Hardening for the internet**: failed logins are also limited per network address, and the API description is not public on hosted installations.

Out of scope: licence check and billing (separate change), self-registration of new businesses, one shared database for all businesses.

## Capabilities

### New Capabilities

- `hosted-installations`: Operating many businesses on a hosted server: one isolated installation per business under its own subdomain with a public certificate, provisioning, updates, suspension, backups and restore per business.
- `app-business-connection`: How the store app finds and connects to a business: business code at first start, check and confirmation with the business name, changing the business, and fixed-URL builds for on-site installations.

### Modified Capabilities

- `staff-access`: Brute-force protection additionally limits failed logins per network address, so an attacker cannot try PINs across many accounts.
- `ticket-printing`: Tickets are sent directly to printer addresses only by installations that run in the restaurant's network; hosted installations keep tickets queued and do not search for printers.

## Impact

- `deploy/`: new hosted setup (`deploy/cloud/`: compose file, Caddy configuration per subdomain, provisioning and backup scripts, env template); existing on-site files unchanged.
- Backend: new public endpoint with the business name for the app's code check; configuration switch for direct printing (print worker, status monitor, test print, printer search); per-address login limit; API description closed on hosted installations; Flyway runs per business database as today.
- App: business code screen, storing the chosen business, base URL derived from the code, "change business" on the login screen; builds with `API_BASE_URL` skip the code.
- Docs: new `docs/cloud-operations.md`; `docs/operations.md` and `docs/printing.md` state that they describe the on-site setup.
- External: Infomaniak server, a domain with a wildcard DNS record, off-server backup storage.
- Follow-ups depending on this: `app-print-bridge`, `self-ordering`, licensing.
