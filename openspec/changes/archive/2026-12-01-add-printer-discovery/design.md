# Design

## Context

See proposal.md for why. The relevant current state:

- Printers are configured at `/admin/printers` (`PrinterAdminController`, `PrinterService`) with name, address, device ID (default `local_printer`), switches, and categories. `/admin/**` requires the admin role (`SecurityConfig`).
- `EposClient` talks ePOS-Print: `POST http://<address>/cgi-bin/epos/service.cgi?devid=...&timeout=...` with a SOAP envelope, over a `HttpClient` pinned to HTTP/1.1 (change `fix-epos-http-version`). An empty `epos-print` document prints nothing and answers `success="true"`; this was verified on the TM-m30III at 192.168.1.115. The Epson web server identified itself as `Server: EPSON-HTTP/1.0` in that analysis, but a 404 for an unknown ePOS path, checked in the restaurant network on 2026-11-30, carried no `Server` header at all, so the header alone cannot identify an Epson printer.
- In production (`deploy/docker-compose.yml`) the backend runs in the default Docker bridge network and is not published: browsers reach it only through Caddy (`reverse_proxy backend:8081`). From the container, unicast connections to the LAN work through outbound NAT; broadcast and multicast do not leave the bridge. The container's own address (172.x) says nothing about the restaurant LAN.
- Caddy sets `X-Forwarded-For` to the client's address. Because it does not trust incoming forwarding headers by default and the backend is reachable only through Caddy, the header holds the real address of the admin's device.

## Goals / Non-Goals

**Goals:**
- Finish a search of one /24 network within about 5 s.
- Work unchanged in the Docker production setup and when the backend runs directly on a machine.

**Non-Goals:**
- No change to how printers are stored, routed, or printed to.
- No background or periodic search; the search runs only when an admin starts it.

## Decisions

### D1: Probe every address over HTTP instead of broadcast discovery
For each host `.1` to `.254` of the network, the server sends the same empty ePOS-Print request as a test print would, but with an empty document, to `devid=local_printer` with a short printer timeout. It classifies the answer:

| Answer | State |
|---|---|
| A parsable ePOS response (any `success`, including device errors) | `READY`; a device error code is returned as a hint, e.g. "device ID is not local_printer" |
| HTTP 404, and "EPSON" in the answer's `Server` or `Location` header or body, or else in the start page `/` | `EPOS_OFF` |
| Anything else (no connection, timeout, other server, other status) | not listed |

*Why:* It is the only method that leaves the Docker bridge, it confirms that the printer is usable from the server (which is what matters for printing), and it needs no new dependency. ePOS answers come only from Epson devices, so other web servers in the network are filtered out by the response format.
*Alternatives:* Epson ENPC (UDP 3289 broadcast), SNMP broadcast, and mDNS. Rejected: they do not leave the bridge network without `network_mode: host`, which would change the deployment for everyone; mDNS support on the TM-m30III is also unconfirmed.

### D2: Parallel probes with short timeouts
Probes run on virtual threads, at most 64 at a time, with a 400 ms connect timeout and a 2 s request timeout (the ePOS `timeout` parameter is 1000 ms). Unused addresses fail at connect, so a full /24 network takes about 2 to 4 s. A `PrinterDiscovery` service owns this and uses its own `HttpClient` with the same HTTP/1.1 settings as `EposClient`; the envelope building and response parsing are shared with `EposClient` instead of duplicated.

Only one search runs at a time. A second request while one is running gets 409 with the message "A search is already running".

### D3: Which network is searched
`POST /admin/printers/discover` with an optional body `{network: "192.168.1"}`.
1. If `network` is given, it must be three octets `a.b.c` (0 to 255) inside 10.0.0.0/8, 172.16.0.0/12, or 192.168.0.0/16. Otherwise: 400 field error on `network`.
2. Otherwise the server takes the client address from `X-Forwarded-For` (the last entry), or from the connection when the header is missing. If it is a private IPv4 address, its /24 network is searched.
3. Otherwise (loopback, IPv6, or public): 400 field error on `network`, "Enter the network to search", so the app asks for it.

The response is `{network, durationMs, printers: [{address, state, hint, configuredPrinter: {id, name} | null}]}`, sorted by the last octet. `configuredPrinter` is set when a configured printer's address equals the found address (host compared without scheme and port 80).

*Why:* The admin's device is almost always in the same network as the printers. Limiting the search to private /24 networks keeps it small and keeps the server from probing addresses outside the restaurant.
*Alternative:* the server's own interfaces. Rejected as default: inside Docker they show only the bridge network.

### D4: App flow
- The Printers page gets a "Search" button (key `printer-search`) next to "Add printer". It opens a dialog with the network field (key `printer-search-network`, empty means "my network"), a search button, a progress indicator while searching, and the result: the searched network ("Searched 192.168.1.x in 2.8 s"), then one row per printer (key `printer-found-<address>`).
- `READY` rows have "Add" (key `printer-found-add-<address>`), which closes the dialog and opens the existing printer form with the address filled in. `_PrinterFormDialog` gets an optional initial address. A hint, if any, is shown under the row.
- `EPOS_OFF` rows show "ePOS-Print off" and "Open setup" (key `printer-found-setup-<address>`), which opens `http://<address>/` in a new browser tab or the system browser via `url_launcher` (new app dependency).
- Rows with `configuredPrinter` show "Added as <name>" and no button.
- A field error on `network` is shown on the field. An empty result says "No Epson printers found in <network>.x".

## Risks / Trade-offs

- [The 404 answer does not name the server (seen on 2026-11-30)] → `EPOS_OFF` falls back to fetching `/` and looking for "EPSON" in the page. Task 1.1 confirms on the real printer that its start page (or a redirect from it) contains "EPSON"; if not, only `READY` printers can be found and the spec's "ePOS-Print off" scenario must be revisited.
- [On Docker Desktop (Mac, Windows) the client address seen through Caddy is the Docker gateway (172.x), so the default network is wrong] → The result always names the searched network; the admin enters the right one. Production runs on Linux, where the client address is kept.
- [A printer has another device ID than `local_printer`] → It still answers with an ePOS error, so it is listed as ready with the hint to check the device ID.
- [Probing 254 addresses looks like a port scan to network monitoring] → Only on admin request, only port 80, only private /24 networks, at most 64 parallel connections.
- [The found address changes later via DHCP] → Unchanged recommendation in `docs/printing.md` to reserve the printer's IP in the router; the search dialog repeats it as a hint.

## Migration Plan

- No database change. Deploy backend and app together; an older app simply has no search button.
- Rollback: deploy the previous build.
