# Proposal

## Why

To add a printer, the admin has to find out its IP address (status sheet, router), type it into the app, and, for a new printer, open the printer's web configuration at that address to enable ePOS-Print. Typing addresses is slow and error-prone on a phone. The printers are already in the same network as the server, so the server can find them and offer them for adding.

## What Changes

- On the Printers page, an admin can start a **search for printers**. The server searches the local network and lists the Epson printers it finds, each with its address and one of these states:
  - **ready**: ePOS-Print answers; the printer can be added with one tap, which opens the existing printer dialog with the address filled in,
  - **ePOS-Print off**: an Epson printer whose ePOS-Print is not enabled; the list links to the printer's web configuration so the admin can enable it, then search again,
  - **already added**: the address belongs to a configured printer, shown with its name.
- The search prints nothing on any device.
- The server searches the network of the admin's device by default, limited to one private /24 network. The page shows which network was searched, and the admin can enter another one (for example `192.168.1`).
- Manual entry of the address stays as it is.

## Capabilities

### New Capabilities
<!-- none -->

### Modified Capabilities
- `ticket-printing`: new requirement "Find printers in the network" next to "Printers and category routing".

## Impact

- **Backend** (`backend/src/main/java/ch/paynesh/pos/printing/`): a discovery service that probes the addresses of one /24 network over ePOS-Print in parallel with short timeouts, and the admin endpoint `POST /admin/printers/discover`. It reuses the HTTP/1.1 client set-up of `EposClient`.
- **App** (`app/lib/admin/printers_screen.dart`, `printers_api.dart`): a search button, the result list, and an address parameter for the existing printer dialog.
- **Deployment**: none. The search works from the Docker bridge network because it only sends unicast HTTP requests; the admin's address comes from the `X-Forwarded-For` header that Caddy already sets.
- **Docs**: `docs/printing.md` describes the search; a fixed IP (DHCP reservation) for each printer stays recommended, because the search only shows the current address.
- **Out of scope**: broadcast or mDNS discovery, finding a printer again by MAC address after its IP changed, non-Epson printers, and networks larger than /24.
