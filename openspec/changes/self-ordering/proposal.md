# Proposal

## Why

Guests should be able to order and pay at the table without waiting for staff: they scan a QR code on the table, put their order together on their phone, pay with TWINT or card, and the kitchen and bar receive their tickets. A printed self-ordering ticket must always mean "paid", so staff never have to check payments; if something goes wrong, the guest comes to the staff with name and time.

## What Changes

- **Table QR codes**: every table gets a random, non-guessable token. Admins can download one PDF with a QR code card per active table (table number, table name, business name, short instruction) and can regenerate the token of a single table, which invalidates its old QR code. The QR code opens the guest ordering page with the table preselected.
- **Guest ordering page** (public web page, no login): shows the active menu with images and prices, a cart with quantities and line notes, and a required guest name. The table comes from the token and cannot be changed by the guest.
- **Pay before print**: submitting the cart creates an order waiting for payment that is not printed and does not count anywhere. The guest is redirected to the payment provider (TWINT or card). Only when the provider confirms the captured payment does the order become sent and its tickets are printed through the existing category routing. Orders that are not paid within a time limit expire.
- **No rejection after payment**: item availability is checked when the cart is submitted. Once the payment is captured, the order is always accepted and printed, also if an item was deactivated in the meantime.
- **Availability check**: self-ordering only accepts orders while the print device of the installation has reported in recently; otherwise the guest sees "Self-ordering is currently not available, please order with the staff" and cannot pay.
- **Tickets**: self-ordering tickets show the guest name and a clear "SELFORDER BEZAHLT" mark.
- **Confirmation page**: after payment the guest sees order number, name, time, table, lines and amount.
- **Guest orders for staff**: staff see guest orders with payment and print status, can search them by name and time, and can reprint their tickets. Paid orders whose tickets were not printed within a few minutes are shown as a warning.
- **Online payment**: each installation uses its own merchant account; admins enter the provider credentials. The payment provider is behind a replaceable interface; Payrexx is the first provider. Payments are captured immediately. There is no automatic refund; refunds are done manually in the provider's dashboard. The installation owner pays no transaction fee to paynesh.
- **New feature `self-ordering`**, off by default, requires `tables`.
- **Privacy**: guest names are removed from guest orders after a retention period.

## Capabilities

### New Capabilities

- `self-ordering`: Guest ordering from a table QR code: guest ordering page, required guest name, order waiting for payment and its expiry, availability check against the print device, confirmation page, guest order list for staff with search, warning for paid but unprinted orders, retention of guest names.
- `online-payment`: Payment of guest orders with an external provider: provider configuration per installation, payment session, verified and idempotent payment notifications, immediate capture, no automatic refund, provider-independent interface with Payrexx as first provider.

### Modified Capabilities

- `table-management`: Tables get a QR token that admins can regenerate, and admins can download a PDF with the QR codes of all active tables.
- `ticket-printing`: Ticket content for self-ordering orders (guest name, "SELFORDER BEZAHLT").
- `order-taking`: Orders can come from guests as well as from staff; orders waiting for payment or expired do not appear in the order history; a paid guest order is never rejected because of inactive items.
- `business-features`: New feature `self-ordering` that requires `tables`.

## Impact

- **Depends on** two changes that do not exist yet: `cloud-hosting` (backend reachable from the internet with a real certificate, one instance per customer) and `app-print-bridge` (the Android app prints the print jobs on the LAN printers and reports a heartbeat). Self-ordering cannot go live before both.
- Backend: new order status for orders waiting for payment and expired orders, order source (staff or guest) and guest name on orders; `sentBy` no longer always a staff member; public, unauthenticated, rate-limited endpoints for menu, cart and order status; payment webhook endpoint; QR token on `DiningTable`; QR PDF generation (new dependency for QR codes, e.g. ZXing); new `Feature.SELF_ORDERING`; Flyway migrations.
- App: guest ordering page (Flutter web, separate entry point), QR PDF download and token regeneration in table administration, guest order list and warning for staff, payment provider settings for admins.
- Reports and history: only sent orders count, as today; guest orders are marked as such.
- External: a Payrexx merchant account per installation (sandbox for development); provider webhooks must reach the backend.
- Docs: setup guide for self-ordering (provider account, credentials, printing the QR codes).
