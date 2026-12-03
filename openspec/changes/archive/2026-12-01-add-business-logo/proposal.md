# Proposal

## Why

Invoices show only the business name as text. Salons and restaurants want their invoices to look like their own, with their company logo, especially on the A4 PDF that goes to customers. Today there is no way to add a logo.

## What Changes

- Admins can upload a company logo (PNG, JPEG, or WebP, at most 5 MB) in the business details, replace it, and remove it.
- The A4 invoice PDF shows the logo at the top of the page, next to the sender block, when a logo is set.
- A new business setting, "Logo on receipts", is off by default. When it is on, the 80 mm invoice receipt prints the logo in black and white above the business name. When it is off, receipts stay as they are.
- A second business setting, "Logo on tickets", is off by default. When it is on, production tickets (kitchen and bar tickets) and STORNO tickets print the logo in black and white below the ticket number. It is independent of "Logo on receipts" and available with any features.
- Each invoice keeps the logo and the receipt setting that were valid when it was issued, like the other business details. Changing or removing the logo later does not change existing invoices, their PDFs, or receipt copies.
- If no logo is set, or both switches are off, invoices, PDFs, receipts, and tickets look as they do today (the PDF still shows a logo that is set).

Both print settings are global for the installation, not per printer.

## Capabilities

### New Capabilities
<!-- none -->

### Modified Capabilities
- `venue-mode`: business details gain a company logo (upload, replace, remove) and the "Logo on receipts" and "Logo on tickets" settings.
- `invoicing`: invoice content and the A4 PDF show the logo that was valid at issue time; invoices stay final with respect to the logo.
- `ticket-printing`: receipt content optionally starts with the logo; production and STORNO tickets optionally show it below the ticket number; reprints keep the original choice.

## Impact

- **Backend**: `settings` (new logo columns, upload, and delete endpoints, `logoOnReceipts` and `logoOnTickets` flags), new logo storage next to the item images, `invoice` (`Invoice.Business` snapshot gains the logo reference and the receipt flag; `InvoicePdf` draws the image; `ReceiptRenderer` adds a logo row), `printing` (`TicketRenderer` adds a logo row when "Logo on tickets" is on; `Ticket` gets an image row; `EposClient` sends an ePOS `<image>` raster). New Flyway migration.
- **API**: `POST /admin/settings/logo` (multipart), `DELETE /admin/settings/logo`, `GET /logos/{ref}`; `GET /settings` and `PUT /admin/settings` gain `logoUrl`, `logoOnReceipts`, and `logoOnTickets`.
- **App (Flutter)**: the settings screen gets a logo picker with preview, a "Logo on receipts" switch, and a "Logo on tickets" switch, reusing the existing `file_picker` and multipart upload.
- **Data**: logo files are never deleted automatically, so old invoices and reprints of old tickets can always be rendered again.
