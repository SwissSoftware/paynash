# Proposal

## Why

A printer with open tickets cannot be deleted, and deactivating it does not close those tickets. The print worker keeps sending a deactivated printer's pending tickets to its address every 16 seconds, forever. The delete error tells the admin to "deactivate the printer instead", which does not help once the printer is already inactive. This happened on 2026-12-01: five printers had been entered as `192.1.168.x` instead of `192.168.1.x`. The admin deactivated them and added them again through the printer search. The old entries could then not be deleted, so each IP appeared twice in the list. The wrong address also went unnoticed because nothing warns about a public or duplicate address, and the status "ready" looks the same as any other text in the list.

## What Changes

- A deactivated printer receives nothing: the print worker no longer sends to inactive printers.
- **Deactivating or deleting a printer with open tickets** asks the admin what to do with them:
  - **Redirect** to another active printer. The default is an active printer with the same address, otherwise one that prints the same categories. Pending tickets get the target's name and next ticket number and print there. Unresolved unclear tickets move to the target unchanged, without being sent, so the target's stations show them for "was printed" or "reprint".
  - **Discard** them. Pending tickets fail with "no active printer" (deactivate) or "printer was deleted" (delete). Without a target, unresolved unclear tickets still block deleting.
- Lines on redirected tickets are routed to the target, so their STORNO prints where they were printed.
- **BREAKING** (API): `DELETE /admin/printers/{id}` and deactivating through `PUT /admin/printers/{id}` answer 409 with the number of open tickets and a suggested target, unless the request says to redirect or discard them. Clients that do not send that choice can no longer deactivate a printer with pending tickets without seeing the 409. Before, deactivating always worked and left the tickets stuck.
- The printer form warns, without blocking, when the address is a public IPv4 address or is already used by another printer.
- The printer list shows the status "ready" in green, and problems in red as before.

## Capabilities

### New Capabilities
<!-- none -->

### Modified Capabilities
- `ticket-printing`: "Delete printers" allows open tickets after a redirect or discard choice. New requirements cover open tickets when a printer is deactivated or deleted, address warnings, and the status colors on the printer page.

## Impact

- **Backend**: `PrintWorker` (skip inactive printers), `PrinterService.update`/`delete` with the open-ticket choice, `PrintJobRepository` (redirect, discard, count open tickets), `PrinterRepository` (move line routing), `PrinterAdminController` and OpenAPI (`docs/api/openapi.json`). No migration is needed: `print_job` already has `printer_id`, `printer_name`, `ticket_no`, and `content`.
- **App**: `app/lib/admin/printers_screen.dart` (open-ticket dialog for deactivate and delete, address warnings, green status) and `printers_api.dart`.
- **Existing data**: on its first run after the update, the worker fails the pending tickets of printers that are already inactive with "no active printer". This clears the stuck entries from 2026-12-01.
- **Out of scope**: the 400 ms connect timeout of the printer search (`add-printer-discovery`) is handled separately. Redirecting tickets that were already printed or failed is also out of scope; reprints already cover those.
