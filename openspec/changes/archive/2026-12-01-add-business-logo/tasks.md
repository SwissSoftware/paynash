# Tasks

## 1. Logo storage

- [x] 1.1 Extract magic-byte checks, pixel-guarded decode, and step-wise resize from `menu.ImageStore` into `common.ImageFiles`; `ImageStore` uses it; verify `ImageUploadTest` still passes unchanged
- [x] 1.2 Add `settings.LogoStore` (design D1): validates via `ImageFiles`, scales longer edge to ≤ 1200 px without upscaling, writes lossless PNG with transparency as `<32 hex>.png` under `${pos.image-dir}/logos`, `find`/`delete`/`read` by ref; verify with `LogoStoreTest` (PNG/JPEG/WebP accepted, PDF/SVG rejected with "Only JPEG, PNG and WebP images are accepted", >5 MB rejected, 3000 px → 1200 px, 300 px not upscaled, transparency kept, invalid ref returns empty)
- [x] 1.3 Add `GET /logos/{ref}` (image/png, immutable cache) and permit `GET`/`HEAD /logos/*` in `SecurityConfig`; verify with a MockMvc test that an unauthenticated request gets the file and an unknown ref gets 404

## 2. Settings: logo and "Logo on receipts"

- [x] 2.1 Add migration `V21__business_logo.sql` (`logo_ref VARCHAR(40) NULL`, `logo_on_receipts` and `logo_on_tickets` `BOOLEAN NOT NULL DEFAULT FALSE`) and map all three in `Settings` / `SettingsRepository`; verify the app context starts and `SettingsControllerTest` passes
- [x] 2.2 Add `SettingsService.replaceLogo(bytes)` / `removeLogo()`: store first, then update the row; never delete old logo files (design D4); verify with tests that a failed upload keeps the old logo and that the old file still exists after replace and remove
- [x] 2.3 Add `POST /admin/settings/logo` (multipart `file`) and `DELETE /admin/settings/logo`; extend `SettingsView` with `logoUrl`, `logoOnReceipts`, and `logoOnTickets`, and `UpdateSettingsRequest` with optional `logoOnReceipts` and `logoOnTickets` (null keeps the current value); verify with `SettingsControllerTest` cases: admin upload/replace/remove, staff gets 403, `PUT` without the flags keeps them, `logoOnTickets` can be saved with `invoices` off, `GET /settings` shows `logoUrl`
- [x] 2.4 Update OpenAPI descriptions of the new and changed endpoints and regenerate `docs/api` if the project keeps it in sync; verify the generated spec lists `/admin/settings/logo`

## 3. Invoice snapshot and A4 PDF

- [x] 3.1 Add `logoRef` and `logoOnReceipts` to `Invoice.Business`, copy them in `InvoiceService` at issue time, and make sure old JSONB rows without the keys read as null/false; verify with `IssueInvoiceTest` (new invoice stores the ref) and a test that reads an invoice inserted with the old JSON shape
- [x] 3.2 Draw the logo in `InvoicePdf` (design D5): box 60 × 20 mm top left at 20 mm, `scaleToFit`, sender block moved below the logo; missing file → no logo and a warning log; verify in `InvoicePdfTest` that a PDF with a logo contains one image XObject, that a PDF without one contains none, and that a 2000 × 200 logo stays within the box (check the image placement/size)
- [x] 3.3 Verify the snapshot: issue an invoice with logo A, replace it with B, and assert the PDF of the first invoice still embeds A (compare image bytes or hash) and a new invoice embeds B; also check that after removing the logo the old PDF still embeds A

## 4. Logo printing on receipts and tickets

- [x] 4.1 Extend `Ticket` with an image row encoded as `@ <ref>`, with decode/encode round trip, and keep `asReprint`/`numbered` working; verify with a unit test that old content (only `# ` and two-space rows) decodes unchanged
- [x] 4.2 `ReceiptRenderer` adds the logo row first (after the KOPIE/STORNIERT banners) only when `business.logoRef != null && business.logoOnReceipts`; verify in `ReceiptRenderingTest` all three cases (on + logo, off + logo, on without logo)
- [x] 4.3 Add a mono raster converter (white background, greyscale, Floyd–Steinberg, ≤ 384 × 200 dots, MSB-first, row-padded) and have `EposClient.envelope` emit `<image width height color="color_1" mode="mono" align="center">` for image rows, skipping the row with a warning if the file is missing; verify with `EposClientTest` (an XML image element with the correct width/height and base64 length = ceil(w/8)·h) and with `FakeEposPrinter` that a receipt with a logo is accepted
- [x] 4.4 `TicketRenderer.order` and `.storno` add the logo row as first content row when a logo is set and "Logo on tickets" is on (settings read in the same transaction as the order send/cancel), so it prints directly below the ticket number (design D6); verify in `TicketRenderingTest`: on + logo → row at index 1 after numbering, off → no row, "Logo on receipts" alone → no row, and `relabeled` still replaces only the number row
- [x] 4.5 `TicketRenderer.testTicket` adds the logo row when a logo is set and either switch is on; verify in `TicketRenderingTest` (both off → no row)
- [x] 4.6 Verify in `ReprintTest` and `OpenTicketsTest` that a ticket created with the logo still prints it after reprint and after a redirect even when "Logo on tickets" was turned off in between, and that a pending ticket created without the logo stays without it after the switch is turned on
- [x] 4.7 Run `FestivalLoadTest` with "Logo on tickets" on and a logo set; verify it passes within the existing limits
- [x] 4.8 Verify that a copy of an invoice issued with "Logo on receipts" on still prints the logo after the setting is turned off (`ReceiptPrintingTest`)
- [x] 4.9 Document both logo switches (size limit, black-and-white advice, default off, test print to check quality) in `docs/printing.md`, `docs/salon-setup.md`, and `docs/event-setup.md`

## 5. App settings screen

- [x] 5.1 Add `logoUrl`, `logoOnReceipts`, and `logoOnTickets` to `AppSettings`, and `uploadLogo(PickedImage)` / `removeLogo()` to `SettingsApi` (reusing `ApiClient.upload`); send both flags with `save`; verify in `settings_test.dart` that JSON parsing and the request bodies are correct
- [x] 5.2 Add a "Logo" section to `SettingsScreen` with a preview, "Upload logo"/"Replace", and "Remove" (with a validation error shown inline), a "Logo on tickets" switch (always shown), and a "Logo on receipts" switch shown only while `invoices` is on; verify with widget tests (preview shown after upload, receipts switch hidden and tickets switch shown with invoices off, error text shown for a rejected file)

## 6. Integration check

- [ ] 6.1 Run `./mvnw verify` in `backend` and `flutter test` in `app`; then on a real setup upload a logo, issue an invoice, open the PDF, turn "Logo on receipts" on, issue another invoice, and confirm the TM-m30III prints the logo while a kitchen ticket does not; then turn "Logo on tickets" on, send an order, and confirm the kitchen ticket prints the logo below its number
