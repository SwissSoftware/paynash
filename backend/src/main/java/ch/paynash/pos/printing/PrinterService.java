package ch.paynash.pos.printing;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import ch.paynash.pos.common.ApiException;
import ch.paynash.pos.settings.Settings;
import ch.paynash.pos.settings.SettingsService;

/** Printer configuration (spec ticket-printing, "Printer configuration"). */
@Service
public class PrinterService {

	private final PrinterRepository printers;

	private final EposClient epos;

	private final TicketRenderer renderer;

	private final PrintJobRepository jobs;

	private final SettingsService settings;

	public PrinterService(PrinterRepository printers, EposClient epos, TicketRenderer renderer,
			PrintJobRepository jobs, SettingsService settings) {
		this.printers = printers;
		this.epos = epos;
		this.renderer = renderer;
		this.jobs = jobs;
		this.settings = settings;
	}

	public record PrinterInput(String name, String address, String deviceId, boolean printsTickets,
			boolean printsReceipts, List<Long> categoryIds, boolean active) {

		public PrinterInput {
			categoryIds = categoryIds == null ? List.of() : List.copyOf(categoryIds);
		}

	}

	/**
	 * What happens to the open tickets of a printer that is deactivated or deleted (change redirect-open-tickets,
	 * design D2): redirect them to {@code target}, or discard them.
	 */
	public record OpenTicketsChoice(Action action, Long target) {

		public enum Action {

			REDIRECT, DISCARD;

			@JsonValue
			public String value() {
				return name().toLowerCase(Locale.ROOT);
			}

			/** "redirect" or "discard"; anything else is a validation error on {@code openTickets}. */
			@JsonCreator
			public static Action parse(String value) {
				for (Action a : values()) {
					if (a.value().equals(value)) {
						return a;
					}
				}
				throw ApiException.validation(OPEN_TICKETS, "Choose redirect or discard");
			}

		}

	}

	/** The printer a 409 "open-tickets" suggests as target. */
	public record TargetRef(long id, String name) {
	}

	static final String OPEN_TICKETS = "openTickets";

	static final String TARGET = "target";

	public List<Printer> list() {
		return printers.findAll();
	}

	@Transactional
	public Printer create(PrinterInput in) {
		check(in, -1);
		try {
			long id = printers.insert(in.name().trim(), in.address().trim(), deviceId(in), in.printsTickets(),
					in.printsReceipts(), in.active());
			printers.setCategories(id, in.categoryIds());
			return get(id);
		}
		catch (DuplicateKeyException ex) {
			throw conflictOnSave(in, -1);
		}
	}

	/**
	 * Saves the printer. Deactivating it with open tickets needs {@code choice} (change redirect-open-tickets, design
	 * D2); otherwise {@code choice} is ignored.
	 */
	@Transactional
	public Printer update(long id, PrinterInput in, OpenTicketsChoice choice) {
		Printer existing = lock(id);
		check(in, id);
		if (existing.active() && !in.active()) {
			handleOpenTickets(existing, choice, false);
		}
		try {
			printers.update(id, in.name().trim(), in.address().trim(), deviceId(in), in.printsTickets(),
					in.printsReceipts(), in.active());
			printers.setCategories(id, in.categoryIds());
		}
		catch (DuplicateKeyException ex) {
			throw conflictOnSave(in, id);
		}
		return get(id);
	}

	/**
	 * Prints a test ticket right away, without the job queue, so the admin sees the result. Nothing is retried. It
	 * shows the logo while a logo is set and either logo switch is on (change add-business-logo).
	 */
	public EposClient.Result testPrint(long id) {
		Printer printer = get(id);
		Settings s = settings.get();
		return epos.print(printer,
				renderer.testTicket(printer, printers.categories(id), s.testPrintLogo() ? s.logoRef() : null));
	}

	public List<PrinterRepository.CategoryRef> categories(long printerId) {
		return printers.categories(printerId);
	}

	public List<PrinterRepository.CategoryRef> unprintedCategories() {
		return printers.unprintedCategories();
	}

	public List<PrinterRepository.StationSeen> stationsShowing(long printerId) {
		return printers.stationsShowing(printerId);
	}

	/**
	 * Deletes the printer, also when it printed before (change delete-printers): its tickets keep its name. With open
	 * tickets it needs {@code choice}, so no ticket is left that would never be printed or resolved (change
	 * redirect-open-tickets, design D2).
	 */
	@Transactional
	public void delete(long id, OpenTicketsChoice choice) {
		Printer printer = lock(id);
		handleOpenTickets(printer, choice, true);
		printers.delete(id);
	}

	/**
	 * Redirects or discards the printer's open tickets as chosen, in the caller's transaction, with the printer row
	 * locked (design D2, D4 to D6). Without open tickets nothing happens. Without a choice, or with an invalid one,
	 * nothing changes and the request is rejected with 409.
	 */
	private void handleOpenTickets(Printer printer, OpenTicketsChoice choice, boolean deleting) {
		PrintJobRepository.OpenTickets open = jobs.countOpen(printer.id());
		if (!open.any()) {
			return;
		}
		if (choice == null || choice.action() == null) {
			int pending = open.pending() + open.printing();
			int total = pending + open.unclear();
			String message = "The printer has " + total + " open ticket" + (total == 1 ? "" : "s")
					+ (open.unclear() > 0 ? " (" + open.unclear() + " unclear)" : "")
					+ ": redirect them to another printer or discard them";
			throw ApiException.conflict(message)
				.with("code", "open-tickets")
				.with("pending", pending)
				.with("unclear", open.unclear())
				.with("suggestedTarget",
						printers.suggestedTarget(printer).map(p -> new TargetRef(p.id(), p.name())).orElse(null));
		}
		if (open.printing() > 0) {
			throw ApiException.conflict("A ticket is being printed right now; try again in a few seconds");
		}
		if (choice.action() == OpenTicketsChoice.Action.DISCARD) {
			if (deleting && open.unclear() > 0) {
				throw invalid(OPEN_TICKETS, open.unclear() == 1
						? "The unclear ticket needs a target printer or a resolution at the station"
						: "The " + open.unclear() + " unclear tickets need a target printer or a resolution at the station");
			}
			jobs.failAllPending(printer.id(), deleting ? PrintJobs.PRINTER_DELETED : PrintJobs.NO_ACTIVE_PRINTER);
			return;
		}
		redirect(printer, target(printer, choice.target()));
	}

	/** The target of a redirect: another printer that exists and is active, locked until the transaction ends. */
	private Printer target(Printer printer, Long targetId) {
		if (targetId == null) {
			throw invalid(TARGET, "Choose the printer to redirect the open tickets to");
		}
		if (targetId == printer.id()) {
			throw invalid(TARGET, "Choose another printer as target");
		}
		Printer target = printers.findByIdForUpdate(targetId)
			.orElseThrow(() -> invalid(TARGET, "The target printer does not exist any more"));
		if (!target.active()) {
			throw invalid(TARGET, "The target printer \"" + target.name() + "\" is not active");
		}
		return target;
	}

	/**
	 * Pending tickets move in their order and get the target's name and next number; reprints keep theirs. Unresolved
	 * unclear tickets move unchanged and are not sent. Lines of the moved tickets' orders count as routed to the target
	 * (design D4, D5).
	 */
	private void redirect(Printer from, Printer to) {
		Set<Long> orders = new LinkedHashSet<>();
		for (PrintJob job : jobs.findPendingForUpdate(from.id())) {
			String content = job.content();
			Integer no = job.ticketNo();
			if (job.reprintOf() == null) {
				no = printers.nextTicketNo(to.id());
				content = Ticket.decode(content).relabeled(to.name(), no).encode();
			}
			if (jobs.redirectPending(job.id(), from.id(), to.id(), content, no) && job.orderId() != null) {
				orders.add(job.orderId());
			}
		}
		for (PrintJob job : jobs.findUnresolvedForUpdate(from.id())) {
			if (jobs.moveUnclear(job.id(), from.id(), to.id()) && job.orderId() != null) {
				orders.add(job.orderId());
			}
		}
		printers.moveLineRouting(orders, from.id(), to.id());
	}

	private static ApiException invalid(String field, String message) {
		return new ApiException(HttpStatus.CONFLICT, message, Map.of(field, message));
	}

	private Printer lock(long id) {
		return printers.findByIdForUpdate(id).orElseThrow(() -> ApiException.notFound("Printer"));
	}

	public Printer get(long id) {
		return printers.findById(id).orElseThrow(() -> ApiException.notFound("Printer"));
	}

	/**
	 * Names are unique and assigned categories must exist. Any number of printers may print a category or receipts,
	 * in every venue mode (change printer-category-routing, spec ticket-printing "Printer configuration").
	 */
	private void check(PrinterInput in, long id) {
		if (printers.existsByName(in.name().trim(), id)) {
			throw ApiException.validation("name", "A printer with this name already exists");
		}
		List<Long> missing = printers.missingCategories(in.categoryIds());
		if (!missing.isEmpty()) {
			throw ApiException.validation("categoryIds", "Unknown category: " + missing.get(0));
		}
	}

	/** Lost a race with another admin; report it the same way as the checks above. */
	private ApiException conflictOnSave(PrinterInput in, long id) {
		check(in, id);
		return ApiException.conflict("The printer configuration was changed meanwhile. Please try again.");
	}

	private static String deviceId(PrinterInput in) {
		return in.deviceId() == null || in.deviceId().isBlank() ? "local_printer" : in.deviceId().trim();
	}

}
