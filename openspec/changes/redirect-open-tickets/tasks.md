# Tasks

## 1. Backend: inactive printers receive nothing (spec: "Inactive printers receive nothing"; design D1)

- [x] 1.1 Make `findPrintersWithDueJobs` select only active printers. In `drain`, fail a pending job of an inactive printer with "no active printer" instead of sending it. Verify with a `PrintWorkerTest` case: a pending job on a printer deactivated afterwards is failed, and the `FakeEposPrinter` receives nothing
- [x] 1.2 Add the startup cleanup that fails pending jobs of inactive printers, next to `recoverInterrupted`. Verify with a test that seeds such a job, runs the startup step, and finds it `failed` with "no active printer", while pending jobs of active printers stay pending
- [x] 1.3 Make `startAttempt` conditional on `status = 'pending'` and the expected `printer_id`, and stop `drain` when it did not take the job. Verify with a test where the job's printer changes between `findNextPending` and `startAttempt`: nothing is sent to the old printer

## 2. Backend: open-ticket check and suggested target (spec: "Open tickets of a deactivated or deleted printer"; design D2, D3)

- [x] 2.1 Add the open-ticket count (pending, unresolved unclear) and the suggested target (same normalized address, then most shared categories, then name) to `PrintJobRepository`/`PrinterRepository`. Verify with unit/integration tests for: same address wins over categories, `http://` and port 80 are ignored, inactive printers and the printer itself are never suggested, and the result is null without an active candidate
- [x] 2.2 Add `handleOpenTickets` to `PrinterService` and call it from `delete` and from `update` when `active` goes from true to false, with the printer row locked. Without a choice and with open tickets: 409 with `code`, `pending`, `unclear`, and `suggestedTarget`. Reject an invalid choice: the target is itself, missing, or inactive, `redirect` has no target, discard on delete with unclear tickets, or a job is `printing`. Verify with `PrinterDeleteTest`/`PrinterAdminTest` cases for each rejection, checking that nothing changed. Also verify that deactivating without open tickets needs no choice
- [x] 2.3 Extend `PrinterAdminController`: `DELETE ?openTickets=redirect|discard&target=` and the PUT body field `openTickets {action, target}`. Update the operation descriptions and `docs/api/openapi.json`. Verify that `OpenApiTest` passes and that a waiter still gets 403

## 3. Backend: redirect and discard (spec: "Redirect open tickets", "Discard open tickets"; design D4 to D6)

- [x] 3.1 Implement redirecting pending jobs in `id` order: new label row and next target number, `printer_id`/`printer_name`/`ticket_no` updated, retry state reset. Reprints keep their content and number. Verify with a test: two pending tickets "KITCHEN OLD 0003/0004" move to "Kitchen" as "KITCHEN 0017/0018", print there in that order, and the old printer is deleted
- [x] 3.2 Move unresolved unclear jobs to the target unchanged. Verify with a test: no print happens, the target's station lists the ticket as unclear, and "reprint" prints it on the target with "REPRINT" and the original number
- [x] 3.3 Move `order_line_printer` rows of the redirected orders from the old printer to the target, and drop the old row where one for the target already exists. Verify with a `CategoryRoutingTest`-style test: cancelling a line from a redirected ticket prints the STORNO on the target, also when the line was already routed to the target
- [x] 3.4 Implement discard: pending jobs fail with "no active printer" (deactivate) or "printer was deleted" (delete), and unclear jobs stay on deactivate. Verify with tests for both actions, including that failed tickets show up as failed in the order's ticket list

## 4. App: open-ticket dialog (design D7)

- [x] 4.1 Add `OpenTicketsChoice` to `PrintersApi.update`/`delete` and parse the 409 `open-tickets` answer into a result with `pending`, `unclear`, and `suggestedTarget`. Extend the fake backend. Verify with `printers_api_test.dart` cases for the 409 parsing and for both request forms
- [x] 4.2 Add the open-ticket dialog for deactivate (saving the form with "active" off) and delete. It has a target dropdown pre-selected from the suggestion, "Redirect", and "Discard" (disabled on delete with unclear tickets, the only button without active printers). Remove "Deactivate instead". Verify with widget tests in `printing_test.dart`: redirect sends the chosen target, discard sends discard, the suggestion is pre-selected, and Discard is disabled when unclear tickets exist on delete

## 5. App: address warnings and status colors (spec: "Printer address warnings", "Printer status colors"; design D7)

- [x] 5.1 Show non-blocking warnings under the address field for a public IPv4 address and for an address used by another printer (normalized as in D3). Verify with widget tests: "192.1.168.106" warns, "192.168.1.106" with an existing printer at the same address names that printer, a hostname gets no network warning, and saving still works
- [x] 5.2 Show "Status: ready" in green and other states except "unknown" in the error color. Verify with a widget test that checks the text color of a ready and an offline printer

## 6. Docs and integration

- [x] 6.1 Update `docs/printing.md`: deactivating and deleting with open tickets, redirect versus discard, the address warning, and the DHCP advice. Verify by reading the section against the app
- [x] 6.2 Run `./mvnw verify` (JDK 21), `flutter analyze`, and `flutter test`, and verify that all pass
- [ ] 6.3 With the local dev data of 2026-12-01: start the backend and check that the pending tickets of printers 7 to 11 are failed and nothing is sent to `192.1.168.x`. Then delete printers 7 to 11, and delete printer 4 with the target "192.168.1.106". Verify that all are gone, and that the unclear ticket of printer 4 is listed at the target's station
