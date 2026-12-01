# Design

## Context

See proposal.md for why. The relevant current state:

- `PrintWorker.drain` sends a printer's oldest pending job (`ORDER BY j.id`) and does not look at `printer.active()`. `findPrintersWithDueJobs` selects by job status only. `startAttempt` sets `printing` by job id alone, without checking the current status or printer.
- `PrintJobs.create` gives a new ticket the printer's next number (`printers.nextTicketNo`) and prepends one large row `Ticket.label(name, no)` ("NAME 0042") via `Ticket.numbered`. A reprint keeps the original content and number (`keepNo`).
- `print_job` stores `printer_id` (`ON DELETE SET NULL`), `printer_name`, `ticket_no`, `content`, `status`, `resolution`, `attempts`, `next_attempt_at`, and `last_error`. Stations list jobs of their assigned printers (`station_printer`, cascades on delete).
- `order_line_printer (order_line_id, printer_id)` records where a line was routed. A unique index covers `(order_line_id, printer_id)`, and `printer_id` is set to NULL on delete (`delete-printers` D2). It does not record which job a line was on.
- `PrinterService.delete` returns 409 while `hasOpenJobs` (pending, printing, or unresolved unclear). `PrinterService.update` saves `active=false` without looking at jobs.
- `ApiException.conflict(msg).with(name, value)` adds properties to the problem response.

## Goals / Non-Goals

**Goals:**
- No ticket is sent twice or lost when redirecting, also while the worker is draining the old printer.
- Deactivate and delete share one open-ticket check and one dialog.

**Non-Goals:**
- No new table or column, and no migration.
- No change to the printer search.

## Decisions

### D1: The worker skips inactive printers
`findPrintersWithDueJobs` joins `printer` and selects only active printers. `drain` re-reads the printer for each job. If the printer is inactive, it marks the job failed with `PrintJobs.NO_ACTIVE_PRINTER` and continues. A separate startup step does the same for all pending jobs of inactive printers, so stuck data from before this change is cleaned once (proposal, Impact).
*Alternative:* leave them pending until the printer is reactivated. Rejected: the spec says inactive printers receive nothing, and pending tickets would keep blocking the printer's delete.

### D2: One open-ticket choice for deactivate and delete
The request names what happens to open tickets:
- `DELETE /admin/printers/{id}?openTickets=redirect&target=<id>` or `?openTickets=discard`
- `PUT /admin/printers/{id}` with an optional body field `openTickets: {action: "redirect" | "discard", target: <id>}`. It is only used when the request sets `active` from true to false.

`PrinterService.handleOpenTickets(printer, choice, deleting)` runs in the same transaction as the update or delete. Without a choice, while the printer has pending or unresolved unclear jobs, it throws 409 with `code: "open-tickets"`, `pending: n`, `unclear: n`, and `suggestedTarget: {id, name} | null`. An invalid choice is also a 409, with a field error message. Invalid choices are: the target is the printer itself, inactive, or missing; `redirect` without a target; or `discard` on delete with unclear jobs.
*Why a query/body field instead of a separate "move tickets" endpoint:* the move and the delete/deactivate must be atomic. Otherwise a ticket created between the two calls is stuck again.

### D3: Suggested target
Active printers other than this one, in order: same normalized address (host without `http://`, trailing `/`, and port 80, compared case-insensitively). Then the most shared ticket categories (at least one). Ties go by name. If there is none: null. The app pre-selects it and lets the admin pick any active printer.

### D4: Redirecting in place, guarded against the worker
In the transaction, the old printer row is first locked (`SELECT ... FOR UPDATE`), so no new job is created for it concurrently. Then:
- If a job of the printer is `printing`, the request fails with 409 "A ticket is being printed right now; try again in a few seconds". The answer is due within the ePOS timeout, so this is rare and short.
- Pending jobs, in `id` order: content gets its first row replaced by `Ticket.label(target.name, next)`, with `next = printers.nextTicketNo(target)`. The update sets `printer_id`, `printer_name`, and `ticket_no`, resets `attempts`, `next_attempt_at`, and `last_error`, and filters on `WHERE id = ? AND status = 'pending' AND printer_id = <old>`. Pending reprints (`reprint_of` set) keep their content and number and only change printer, because a reprint keeps the original number (spec "Reprint").
- Unresolved unclear jobs: only `printer_id` and `printer_name` change, so the target's stations list them. A "reprint" then goes to the target with the original label and number.
- `startAttempt` becomes conditional (`WHERE id = ? AND status = 'pending' AND printer_id = ?`) and returns whether it took the job. If it did not, `drain` stops for that printer. A worker that read the job before the redirect then cannot send it to the old address.

*Alternative:* insert copies on the target and fail the originals. Rejected: the failed originals would show up as failures and could be reprinted, which risks a double ticket in the kitchen.

### D5: Line routing follows the redirect
`order_line_printer` does not know which job a line was on. For the orders of the redirected jobs, rows of the old printer move to the target. Where the line is already routed to the target, the old row is deleted instead, because of the unique index. Rows of the old printer for other orders stay as they are: on delete they become NULL (fallback to current category printers), on deactivate they keep the inactive printer.

### D6: Discard
Pending jobs become `failed` with `last_error` "no active printer" (deactivate) or "printer was deleted" (delete, `PrintJobs` constant shared with D3 of `delete-printers`). The same `WHERE status = 'pending' AND printer_id = <old>` guard applies. Unclear jobs are untouched on deactivate. On delete they make discarding invalid (D2).

### D7: App
- `PrintersApi.update` and `delete` accept an optional `OpenTicketsChoice`. A 409 with `code: "open-tickets"` becomes an `OpenTicketsRequired(pending, unclear, suggestedTarget)` result instead of an error text.
- One dialog (key `printer-open-tickets`) for both actions: "N open tickets (M unclear)". It has a dropdown of active printers (key `printer-open-tickets-target`, pre-selected from `suggestedTarget`), "Redirect" (key `printer-open-tickets-redirect`) and "Discard" (key `printer-open-tickets-discard`). "Discard" is disabled on delete when M > 0, with the hint to choose a target or resolve at the station. With no active printer, only "Discard" is offered. The existing "Deactivate instead" button of the delete dialog is removed: it no longer solves anything.
- Address warnings are computed in the form from the entered address and the loaded printer list, shown under the field (keys `printer-address-public`, `printer-address-duplicate`), and do not block saving. The private-range check matches `DiscoveryNetwork.isPrivate`. The duplicate check uses the same normalization as D3.
- Status line: "ready" uses a fixed green (`Colors.green.shade700`, readable in light and dark theme). Other states except "unknown" keep `colorScheme.error`.

## Risks / Trade-offs

- [Redirected tickets have older ids than the target's own pending tickets, so they print first while carrying higher numbers] → Only when the target has a queue at the moment of the redirect. The tickets are older orders, so printing them first is the fairer order. The number mismatch is documented and accepted.
- [D5 moves all of the old printer's line routes for an order, also lines of an already printed ticket of the same order] → Their STORNO prints on the target, which is where the admin just sent that printer's work. This is acceptable and better than losing it.
- [Changing the PUT contract] → The old app sends no `openTickets` field and gets a 409 with a readable message when deactivating a printer with open tickets. Deploy backend and app together.
- [The startup cleanup (D1) fails pending tickets that an admin meant to keep for a later reactivation] → Such tickets were never going to print, which is the bug being fixed. They stay visible as failed and can be reprinted after reactivation.

## Migration Plan

- No schema migration. Deploy backend and app together.
- On first start, D1 fails pending jobs of inactive printers. In the dev data of 2026-12-01 this releases printers 7 to 11. Printer 4 still has one unresolved unclear ticket, so it needs a target or a resolution to be deleted.
- Rollback: the previous build. Redirected jobs remain valid jobs of their new printer.
