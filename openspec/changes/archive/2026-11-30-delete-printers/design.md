# Design

## Context

See proposal.md for why. Today `printer` is referenced by:
- `print_job.printer_id` (no `ON DELETE`): the ticket history reads the printer's name through a join, reprints go to this printer.
- `order_line_printer (order_line_id, printer_id)` as primary key, no `ON DELETE`: where a sent line was routed, so its STORNO goes to the same printers.
- `printer_category` and `station_printer`, both `ON DELETE CASCADE`.

So a printer that ever printed cannot be deleted at the database level.

## Decisions

### D1: Tickets keep the printer's name
`V20__delete_printers.sql` adds `print_job.printer_name VARCHAR(60)`, fills it from `printer` for existing jobs, and every new job stores the name of its printer. `print_job.printer_id` gets `ON DELETE SET NULL`. Reads use `coalesce(p.name, j.printer_name)`, so a renamed printer still shows its current name while it exists, and a deleted printer shows the name it had.

*Alternative:* keep deleted printers as hidden rows (soft delete). Rejected: every printer query would need a filter, and the printer name stays reserved forever.

### D2: Line routing remembers that a printer was deleted
`order_line_printer` loses its primary key; `printer_id` becomes nullable with `ON DELETE SET NULL`, and a unique index on `(order_line_id, printer_id)` keeps one row per line and printer. A row with `printer_id` NULL means "this line was printed on a printer that was deleted".

STORNO routing per line: the routed printers that still exist, plus, if the line has a NULL row, the printers its category is assigned to now (with tickets on), the same lookup as for sending. Lines without any row stay unprinted as before.

*Why:* Without the marker, a line whose printer was deleted looks like a line that was never printed, and the kitchen would never learn about the cancellation.

### D3: Reprint of a deleted printer's ticket fails
`PrintJobs.reprint` already creates a failed job when the job has no printer. The error becomes "printer was deleted" when the job has `printer_name` but no `printer_id`. The content of a ticket names its printer, and the original lines of the job are not recorded, so sending it to another printer could print the wrong lines.

### D4: Open tickets block the delete
`DELETE /admin/printers/{id}` returns 409 "The printer still has open tickets: let them finish, resolve them at the station, or deactivate the printer instead" while the printer has jobs in `pending` or `printing`, or `unclear` without resolution. Otherwise it deletes the printer in one transaction (cascades and SET NULL do the rest) and returns 204. The status monitor forgets the printer.

### D5: App
The printer form gets a "Delete" button (key `printer-delete`) for existing printers. A confirmation dialog (key `printer-delete-confirm`) says that tickets already printed keep its name. A 409 is shown in the dialog with a "Deactivate instead" button (key `printer-delete-deactivate`) that saves the printer as inactive.

## Risks / Trade-offs

- [A line's category is assigned to no printer when it is cancelled after its printer was deleted] → No STORNO is printed, as for lines that were never printed. Rare: the admin deleted the printer and did not reassign its categories.
- [Constraint names in the migration] → The migration uses the default PostgreSQL names (`print_job_printer_id_fkey`, `order_line_printer_pkey`, `order_line_printer_printer_id_fkey`); a migration test checks the new behavior.

## Migration Plan

`V20` only adds a column and changes constraints; existing data stays valid. Rollback: the previous build ignores `printer_name`; deleted printers stay deleted.
