# Proposal

## Why

Printers can only be deactivated, never deleted. Printers added by mistake, test entries, printers with a wrong address, and printers that were replaced stay in the list forever. With the printer search (`add-printer-discovery`) adding printers gets easier, so wrong or duplicate entries become more likely, and admins need a way to remove them.

## What Changes

- Admins can **delete a printer** from the printer form, after a confirmation. This also works for a printer that already printed tickets.
- The order history keeps showing which printer printed a ticket: each ticket keeps the printer's name.
- Cancelling a line whose printer was deleted prints the STORNO ticket on the printers that its category is assigned to now. A reprint of a ticket from a deleted printer fails visibly ("printer was deleted") instead of printing somewhere else.
- A printer with open tickets (waiting, being printed, or unclear and not yet resolved) cannot be deleted; the admin is told to let them finish, resolve them, or deactivate the printer instead.
- Its category assignments and station assignments are removed with it.

## Capabilities

### New Capabilities
<!-- none -->

### Modified Capabilities
- `ticket-printing`: new requirement "Delete printers"; "Cancellation tickets" gets the case of a deleted printer.

## Impact

- **Backend**: migration `V20__delete_printers.sql` (ticket keeps the printer name; references to the printer from tickets and line routing are cleared instead of blocking the delete), `DELETE /admin/printers/{id}`, STORNO routing in `PrintJobs`.
- **App**: "Delete" in the printer form with confirmation and the "open tickets" error (`app/lib/admin/printers_screen.dart`, `printers_api.dart`).
- **Out of scope**: deleting several printers at once, and moving open tickets to another printer.
