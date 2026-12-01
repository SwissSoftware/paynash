# Tasks

## 1. Check the printer's answers

- [x] 1.1 On the real TM-m30III, record the answers the search relies on (design D1, Risks): with ePOS-Print on, `curl -i` the empty ePOS request and note status, `Server` header, and body; with ePOS-Print off, the same request and note status and `Server` header; with a wrong `devid`, note the error code. Verify by writing the three answers into the design's Context; if the 404 has no `EPSON` server header, switch D1 to the `/` page check before continuing

## 2. Backend: search (spec: ticket-printing)

- [x] 2.1 Share the ePOS envelope building and response parsing between `EposClient` and a new `PrinterDiscovery` service, and implement the probe of a list of target addresses (virtual threads, at most 64 parallel, 400 ms connect, 2 s request, HTTP/1.1) with the classification of design D1. Verify with tests against `FakeEposPrinter` instances on localhost ports: an ePOS printer is `READY`, a device error is `READY` with a hint, an Epson 404 is `EPOS_OFF`, a plain HTTP server and a closed port are not listed, and the fake records no printed content
- [x] 2.2 Resolve the network to search (design D3): given `network` validated as a private `a.b.c`, else the private /24 of `X-Forwarded-For` (last entry) or the remote address, else a field error on `network`. Verify with unit tests: 192.168.1.23 → 192.168.1, 10.0.5.7 → 10.0.5, 172.20.1.9 → 172.20.1, 127.0.0.1 and IPv6 and 8.8.8.8 → field error, given `8.8.8`, `192.168.1.0/24`, and `300.1.1` → field error
- [x] 2.3 Add `POST /admin/printers/discover` returning network, duration, and the found printers sorted by address with `configuredPrinter` for addresses of configured printers; a second concurrent search gets 409. Verify with integration tests (with the network scan pointed at fake printers): result shape and order, a configured printer is marked with its name, waiter gets 403, no session gets 401, invalid network gets 400 with nothing probed
- [x] 2.4 Document the endpoint in OpenAPI and verify that `OpenApiTest` lists `/admin/printers/discover`

## 3. App: search on the Printers page

- [x] 3.1 Add `discover({String? network})` and the result models to `printers_api.dart`, and the discover route to the fake backend. Verify with a unit test that results with and without `configuredPrinter` and hint parse
- [x] 3.2 Add the search dialog (design D4): network field, search with progress, searched network and duration, rows for ready, ePOS-Print off, and already added printers, empty result text, field error on the network. Verify with widget tests in `printing_test.dart`: a search lists the three kinds of rows, an empty result shows the text, a field error is shown on the network field, an entered network is sent
- [x] 3.3 "Add" opens the existing printer form with the address filled in and device ID `local_printer`; saving creates the printer. "Open setup" opens `http://<address>/` through `url_launcher`. Verify with widget tests: Add then Save creates a printer with the found address; Open setup calls the launcher with the printer's URL (launcher injected as a fake)

## 4. Docs and integration

- [x] 4.1 Describe the search in `docs/printing.md` (Configuration in the app; printer setup step 4 can use "Open setup" instead of typing the address) and keep the DHCP reservation advice. Verify by reading the section against the app
- [x] 4.2 Run the full backend suite (`./mvnw verify` with JDK 21), `flutter analyze`, and `flutter test`, and verify that everything passes
- [x] 4.3 In the restaurant network with the Docker setup, search from a phone: verify that the TM-m30III is listed as ready (or "ePOS-Print off" after disabling it), that adding it prints a test ticket, and that no printer printed during the search
