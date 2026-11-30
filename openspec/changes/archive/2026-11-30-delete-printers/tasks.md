# Tasks

## 1. Backend (spec: ticket-printing)

- [x] 1.1 Add `V20__delete_printers.sql` (design D1, D2): `print_job.printer_name` filled from `printer`, `print_job.printer_id` `ON DELETE SET NULL`, `order_line_printer` without primary key, nullable `printer_id` with `ON DELETE SET NULL`, unique index on `(order_line_id, printer_id)`. Store the printer name on every new job and read `coalesce(p.name, j.printer_name)`. Verify with a test: deleting a printer row keeps its jobs with the name and turns its line rows into NULL rows
- [x] 1.2 Add `DELETE /admin/printers/{id}`: 409 while the printer has pending, printing, or unresolved unclear jobs, otherwise delete and 204; unknown id 404 (design D4). Verify with integration tests: delete an unused printer, delete a used printer and its tickets still show the name in the order history, a pending ticket blocks with 409 and nothing changes, waiter 403, categories of the deleted printer are listed as not printed
- [x] 1.3 Route STORNO of lines whose printer was deleted to the printers currently assigned to their category, and fail reprints of a deleted printer's ticket with "printer was deleted" (design D2, D3). Verify with tests: the "Printer of the line was deleted" scenario prints on "Bar 2", a line with no printer stays unprinted, a line printed on a deleted and an existing printer gets STORNO on the existing one and the current assignment, a reprint fails with the message
- [x] 1.4 Document the endpoint in OpenAPI and verify that `OpenApiTest` lists `DELETE /admin/printers/{id}`

## 2. App

- [x] 2.1 Add `delete(int id)` to `printers_api.dart`, the delete route to the fake backend, and "Delete" in the printer form with confirmation, the 409 message, and "Deactivate instead" (design D5). Verify with widget tests in `printing_test.dart`: delete after confirming removes the printer, cancelling keeps it, open tickets show the message and "Deactivate instead" saves the printer as inactive

## 3. Integration

- [x] 3.1 Run the full backend suite (`./mvnw verify` with JDK 21), `flutter analyze`, and `flutter test`, and verify that everything passes
