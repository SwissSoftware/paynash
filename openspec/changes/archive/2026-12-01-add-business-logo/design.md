# Design

## Context

- Business details live in the single `installation_settings` row (`Settings`, `SettingsService.updateDetails`, `PUT /admin/settings`). `GET /settings` is readable by every logged-in user.
- An issued invoice keeps a JSONB copy of the business details (`invoice.business` → `Invoice.Business`). `InvoicePdf` and `ReceiptRenderer` render only from the stored invoice (spec invoicing, "Invoices are final").
- Item images use `menu.ImageStore`. It checks the magic bytes, allows at most 5 MB and 50 MP, scales to 512 px, stores lossy WebP under a content-hash name in `pos.image-dir`, and serves files at `/images/{ref}` with immutable caching.
- Receipts are `Ticket`s made of text rows and stored as text in `print_job.content` (`# ` = large, two spaces = normal). `EposClient.envelope` turns the rows into ePOS-Print XML. Reprints and copies decode the stored content again.
- The app already uploads multipart files (`ApiClient.upload`, `file_picker`) for item images.

## Goals / Non-Goals

**Goals:**
- One logo per installation, with sharp output in the PDF and on 80 mm thermal paper.
- Old invoices render identically forever, even after the logo is replaced or removed.
- No change to the print-job guarantees (statuses, retries, no duplicates).

**Non-Goals:**
- SVG or vector logos, cropping or editing in the app, and different logos per printer or per document.
- Settings per printer (the two switches are global), and the logo on the sales report or the order export.

## Decisions

### D1: Separate `LogoStore` that stores PNG, not WebP
Logos need transparency, sharp edges, and more resolution than item thumbnails. OpenPDF cannot embed WebP. The store keeps `ImageStore`'s checks (magic bytes, 5 MB, 50 MP pixel guard, decode error → `file` validation error). It scales so the longer edge is at most 1200 px, never scales up, and writes **lossless PNG**. The file name is a content hash (`<32 hex>.png`) in `${pos.image-dir}/logos`. Files are served at `GET /logos/{ref}` with immutable caching and without authentication, like item images. A logo is public anyway.
- *Alternative*: reuse `ImageStore` as is. Rejected because 512 px lossy WebP looks blurry in the A4 header and needs converting for every PDF.
- *Alternative*: store the logo in the database (BYTEA). Rejected for consistency with item images and so the logo can be served with HTTP caching.
- Shared validation code (magic bytes, decode with pixel guard, step-wise resize) moves into a small public helper `common.ImageFiles` so both stores use it, instead of being copied.

### D2: Settings columns and endpoints
New Flyway migration `V21__business_logo.sql`: `installation_settings.logo_ref VARCHAR(40) NULL`, `logo_on_receipts BOOLEAN NOT NULL DEFAULT FALSE`, and `logo_on_tickets BOOLEAN NOT NULL DEFAULT FALSE`.
- `POST /admin/settings/logo` (multipart `file`) stores the file first and then sets `logo_ref` in a transaction. A failed upload leaves the old logo unchanged.
- `DELETE /admin/settings/logo` sets `logo_ref` to null.
- `PUT /admin/settings` gains `logoOnReceipts` and `logoOnTickets` (both optional; a missing value keeps the current one, so older app versions do not reset them). Unlike the address, neither depends on `invoices`.
- `SettingsView` gains `logoUrl` (`/logos/<ref>` or null), `logoOnReceipts`, and `logoOnTickets`.
- Admin-only through the existing `/admin/**` security rule.

### D3: Snapshot on the invoice, no schema change for invoices
`Invoice.Business` gains `logoRef` (nullable) and `logoOnReceipts` (boolean). Both are copied in `InvoiceService` together with the other details. Because `business` is JSONB, old invoices simply have no such keys. Jackson maps them to null/false, which means no logo, so no data migration is needed. Old invoices keep rendering exactly as before.

### D4: Logo files are never deleted automatically
Replacing or removing the logo only changes `logo_ref`; the old file stays on disk. Old invoices (D3) and stored print jobs (D6) reference logos by hash, so a reprint or a PDF months later needs the file. Checking every reference (invoice JSONB and `print_job.content`) before deleting would add complexity for very little disk space: there is one logo per installation, it changes rarely, and each file is at most a few hundred KB. If a referenced file is missing anyway (for example after a manual disk cleanup), the PDF, receipt, or ticket is rendered **without the logo** and a warning is logged. Rendering and printing never fail because of the logo.
- *Alternative*: reference-counted deletion like `MenuAdminService.deleteAfterCommitIfUnused`. Rejected, because tickets store the reference in free text, and the saving is negligible.

### D5: PDF layout
`InvoicePdf` draws the logo in a fixed box at the top left, 20 mm from the top: at most 60 mm wide and 20 mm high, scaled to fit while keeping the aspect ratio, using `Image.getInstance(pngBytes)` + `scaleToFit` + absolute position. With a logo, the sender block moves down by the logo's real height plus 3 mm. It must stay above the content start (`BODY_TOP` = 95 mm) and clear of the address window (118 mm from the left), so the box limits guarantee the layout. Without a logo, the layout is unchanged.
- *Alternative*: logo top right. Rejected because the right column is the C5 envelope window area, and top left is the Swiss convention for the sender.

### D6: Logo row in `Ticket` and ePOS `<image>`
`Ticket.Row` gets a third kind, an image row, encoded in `print_job.content` as `@ <logoRef>`. Existing content never starts with `@ ` (rows start with `# ` or two spaces), so old jobs decode as before. `ReceiptRenderer` adds the row first (after the KOPIE/STORNIERT banners) when `business.logoRef != null && business.logoOnReceipts`. `TicketRenderer.order` and `.storno` take the current `Settings` and add the row as the first row of their content when `logoRef != null && logoOnTickets`. Because `Ticket.numbered` puts the number row in front, the logo ends up directly below "BAR 0142", and `relabeled` (which replaces row 0) keeps working. The decision is stored in the job content when the ticket is created, so reprints (`asReprint`), redirected tickets, and tickets waiting for paper print as they were created. `testTicket` adds the row when a logo is set and either switch is on. Reading the settings when tickets are created costs one row read that `lockFeaturesForOrder` already does in the same transaction; the logo fields are read together with it.

`EposClient.envelope` turns an image row into `<image width="W" height="H" color="color_1" mode="mono" align="center">base64</image>`. It loads the PNG through `LogoStore`, scales it to at most 384 dots wide (about 48 mm of the 576-dot / 72 mm printable width; it looks balanced and keeps the data small) and at most 200 dots high. It composites transparency onto white, converts to grey, and applies Floyd–Steinberg dithering to 1 bit, packed MSB-first and row-padded to full bytes, as ePOS-Print expects. The raster is computed when the job is sent, not stored in the job, so `print_job.content` stays small and readable. Because the file is content-addressed and never changes, a reprint prints the same pixels. If the file is missing, the row is skipped (D4).
- *Alternative*: store the base64 raster in the print job. Rejected because it makes rows of ~10 KB, and the content-hash reference already guarantees the same output.
- *Alternative*: ESC/POS `GS v 0`. Not applicable, because printing uses ePOS-Print XML over HTTP.

### D7: App
`SettingsScreen` gets a "Logo" section in the business details: a preview (`Image.network(api.resolve(logoUrl))`), "Upload logo" / "Replace", and "Remove", reusing `pickImageFromDevice` and `ApiClient.upload`. A "Logo on tickets" switch is always shown, and a "Logo on receipts" switch is shown only while `invoices` is on. Both are saved with the details form. `AppSettings` gains `logoUrl`, `logoOnReceipts`, and `logoOnTickets`.

## Risks / Trade-offs

- [Thermal output of colour or thin-line logos may look poor in 1-bit] → Dithering plus a test print. The setting is off by default, and the admin can upload a black-and-white version.
- [Larger ePOS payloads slow printing; at a festival every kitchen and bar ticket would carry the logo] → Capped at 384 × 200 dots, which is about 9.6 KB raw and about 13 KB base64 per ticket. That is fine on the LAN, and the switch is off by default. `FestivalLoadTest` is run once with "Logo on tickets" on to confirm the throughput.
- [The logo takes paper on every kitchen ticket] → Off by default and the admin's choice. The height is capped at 200 dots (about 25 mm).
- [Logo files accumulate after many replacements] → Bounded by how often the logo changes; they are small (D4).
- [Missing logo file on disk] → Render without the logo and log a warning. The invoice itself is never blocked.
- [Older app sends `PUT /admin/settings` without the new flags] → The fields are optional and keep the current values.

## Migration Plan

1. Deploy the backend with `V21__business_logo.sql`. The new columns have safe defaults, and existing invoices render unchanged.
2. Deploy the app. Older apps keep working, because they just do not show the logo controls.
3. Rollback: the app ignores the extra fields. The backend can be rolled back after dropping the three columns. The old backend would print the `@ <ref>` row of a waiting print job as plain text, so roll back only when no print job is `pending`. Logo files can stay on disk.
