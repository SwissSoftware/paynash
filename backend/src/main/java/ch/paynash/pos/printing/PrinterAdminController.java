package ch.paynash.pos.printing;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/admin/printers")
@Tag(name = "Admin: printers")
public class PrinterAdminController {

	private final PrinterService service;

	private final PrinterStatusMonitor monitor;

	private final PrinterDiscovery discovery;

	private final DirectPrinting direct;

	public PrinterAdminController(PrinterService service, PrinterStatusMonitor monitor, PrinterDiscovery discovery,
			DirectPrinting direct) {
		this.service = service;
		this.monitor = monitor;
		this.discovery = discovery;
		this.direct = direct;
	}

	/**
	 * {@code printsTickets} means the printer prints the lines of {@code categories}, {@code printsReceipts} that it
	 * prints invoice receipts. {@code status} is the printer's last known state and {@code statusCheckedAt} when it
	 * was seen. {@code stations} are the active stations showing the printer, each with the time of its last poll.
	 */
	public record PrinterView(long id, String name, String address, String deviceId, boolean printsTickets,
			boolean printsReceipts, List<PrinterRepository.CategoryRef> categories, boolean active,
			PrinterState status, Instant statusCheckedAt, List<PrinterRepository.StationSeen> stations) {

	}

	/**
	 * The printers, and the categories no active printer with tickets on prints (shown as information only).
	 * {@code directPrinting} is false on a hosted installation: it does not print, test, or search for printers itself
	 * (change cloud-hosting, design D5).
	 */
	public record PrintersView(List<PrinterView> printers, List<PrinterRepository.CategoryRef> unprintedCategories,
			boolean directPrinting) {
	}

	private PrinterView view(Printer p) {
		PrinterStatusMonitor.Status s = monitor.status(p.id());
		return new PrinterView(p.id(), p.name(), p.address(), p.deviceId(), p.printsTickets(), p.printsReceipts(),
				service.categories(p.id()), p.active(), s.state(), s.checkedAt(), service.stationsShowing(p.id()));
	}

	public record PrinterRequest(@NotBlank @Size(max = 60) String name,
			@NotBlank @Size(max = 255) @Pattern(regexp = "\\s*(https?://)?[A-Za-z0-9.\\-\\[\\]:]+/?\\s*",
					message = "Enter an IP address or host name, optionally with port") String address,
			@Size(max = 60) String deviceId, Boolean printsTickets, Boolean printsReceipts, List<Long> categoryIds,
			Boolean active) {

		PrinterService.PrinterInput toInput() {
			return new PrinterService.PrinterInput(name, address, deviceId, Boolean.TRUE.equals(printsTickets),
					Boolean.TRUE.equals(printsReceipts), categoryIds, active == null || active);
		}

	}

	public record TestPrintView(boolean success, String error) {
	}

	/** {@code network} is the first three octets of a private network, e.g. "192.168.1"; empty means the admin's. */
	public record DiscoverRequest(String network) {
	}

	public record ConfiguredPrinterRef(long id, String name) {
	}

	/**
	 * A printer found by the search. {@code state} READY: ePOS-Print answers; EPOS_OFF: an Epson printer without
	 * ePOS-Print. {@code configuredPrinter} is set when a configured printer has this address.
	 */
	public record FoundPrinterView(String address, PrinterDiscovery.State state, String hint,
			ConfiguredPrinterRef configuredPrinter) {
	}

	public record DiscoveryView(String network, long durationMs, List<FoundPrinterView> printers) {
	}

	@GetMapping
	@Operation(summary = "List all printers",
			description = "unprintedCategories are the categories no active printer with tickets on prints. "
					+ "directPrinting false: a hosted installation that keeps tickets queued for a device in the "
					+ "restaurant and rejects test prints and printer searches.")
	public PrintersView list() {
		return new PrintersView(service.list().stream().map(this::view).toList(), service.unprintedCategories(),
				direct.enabled());
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Add a printer",
			description = "printsTickets with categoryIds: prints the lines of those categories. printsReceipts: prints "
					+ "invoice receipts. A category may be assigned to several printers.")
	public PrinterView create(@Valid @RequestBody PrinterRequest r) {
		return view(service.create(r.toInput()));
	}

	@PutMapping("/{id}")
	@Operation(summary = "Edit, deactivate, or reactivate a printer",
			description = "Tickets already queued for this printer are still sent to it.")
	public PrinterView update(@PathVariable long id, @Valid @RequestBody PrinterRequest r) {
		return view(service.update(id, r.toInput()));
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Delete a printer",
			description = "Also a printer that printed before: its tickets keep its name. 409 while it has pending, "
					+ "printing, or unresolved unclear tickets.")
	public void delete(@PathVariable long id) {
		service.delete(id);
		monitor.forget(id);
	}

	@PostMapping("/{id}/test")
	@Operation(summary = "Print a test ticket now and report whether it worked",
			description = "409 on a hosted installation (directPrinting false).")
	public TestPrintView testPrint(@PathVariable long id) {
		direct.require(DirectPrinting.TEST_PRINT_OFF);
		EposClient.Result result = service.testPrint(id);
		return new TestPrintView(result instanceof EposClient.Result.Printed, result.error());
	}

	@PostMapping("/discover")
	@Operation(summary = "Search a network for Epson printers",
			description = "Probes the addresses .1 to .254 of one private /24 network over ePOS-Print without printing. "
					+ "Without network, the network of the calling device is searched. 409 while a search is running "
					+ "and on a hosted installation (directPrinting false).")
	public DiscoveryView discover(@RequestBody(required = false) DiscoverRequest r, HttpServletRequest request) {
		direct.require(DirectPrinting.SEARCH_OFF);
		String network = DiscoveryNetwork.resolve(r == null ? null : r.network(), request.getHeader("X-Forwarded-For"),
				request.getRemoteAddr());
		PrinterDiscovery.Result result = discovery.search(network);
		List<Printer> configured = service.list();
		return new DiscoveryView(result.network(), result.durationMs(), result.printers()
			.stream()
			.map(f -> new FoundPrinterView(f.address(), f.state(), f.hint(), configured.stream()
				.filter(p -> host(p.address()).equals(host(f.address())))
				.findFirst()
				.map(p -> new ConfiguredPrinterRef(p.id(), p.name()))
				.orElse(null)))
			.toList());
	}

	/** An address without scheme, trailing slash, and default port, for comparing. */
	static String host(String address) {
		String a = address.trim().toLowerCase(Locale.ROOT).replaceFirst("^https?://", "");
		if (a.endsWith("/")) {
			a = a.substring(0, a.length() - 1);
		}
		return a.endsWith(":80") ? a.substring(0, a.length() - 3) : a;
	}

}
