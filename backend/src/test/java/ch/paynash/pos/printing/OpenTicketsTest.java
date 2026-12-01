package ch.paynash.pos.printing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import ch.paynash.pos.support.FakeEposPrinter;

/**
 * Spec ticket-printing, "Open tickets of a deactivated or deleted printer", "Redirect open tickets", and "Discard open
 * tickets" (change redirect-open-tickets).
 */
class OpenTicketsTest extends PrintingTestSupport {

	private String admin;

	private String waiter;

	private long beer;

	private long pizza;

	@BeforeEach
	void setUp() throws Exception {
		admin = adminToken();
		waiter = waiterToken();
		beer = item("Beer", "Lager", Station.BAR);
		pizza = item("Pizza", "Margherita", Station.KITCHEN);
	}

	private long printerAt(String name, String address, boolean active, String... categories) {
		long id = printerRepository.insert(name, address, "local_printer", true, false, active);
		for (String category : categories) {
			assign(id, category);
		}
		return id;
	}

	private Printer printer(long id) {
		return printerRepository.findById(id).orElseThrow();
	}

	private void lastTicketNo(long printerId, int no) {
		jdbc.sql("UPDATE printer SET last_ticket_no = ? WHERE id = ?").params(no, printerId).update();
	}

	private ResultActions deleteWith(long id, String query) throws Exception {
		return as(admin, delete("/admin/printers/" + id + (query.isEmpty() ? "" : "?" + query)));
	}

	private ResultActions deactivate(long id, String openTickets) throws Exception {
		Printer p = printer(id);
		String body = "{\"name\":\"" + p.name() + "\",\"address\":\"" + p.address()
				+ "\",\"printsTickets\":true,\"active\":false,\"categoryIds\":[" + categoryIds(id) + "]"
				+ (openTickets == null ? "" : ",\"openTickets\":" + openTickets) + "}";
		return as(admin, put("/admin/printers/" + id).contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private String categoryIds(long printerId) {
		return String.join(",", printerRepository.categories(printerId).stream().map(c -> String.valueOf(c.id())).toList());
	}

	// --- suggested target (design D3)

	@Test
	void sameAddressWinsOverCategories() {
		long old = printerAt("Kitchen old", "192.168.1.106", false, "Pizza");
		printerAt("Pass", "192.168.1.50", true, "Pizza");
		long kitchen = printerAt("Kitchen", "http://192.168.1.106:80/", true);

		assertThat(printerRepository.suggestedTarget(printer(old))).map(Printer::id).hasValue(kitchen);
	}

	@Test
	void mostSharedCategoriesThenNameWithoutTheSameAddress() {
		long bar = printerAt("Bar", "192.168.1.10", true, "Beer", "Pizza");
		printerAt("Pass", "192.168.1.11", true, "Pizza");
		long bar2 = printerAt("Bar 2", "192.168.1.12", true, "Beer", "Pizza");
		printerAt("Bar 3", "192.168.1.13", true, "Beer", "Pizza");

		assertThat(printerRepository.suggestedTarget(printer(bar))).map(Printer::id).hasValue(bar2);
	}

	@Test
	void inactivePrintersAndThePrinterItselfAreNeverSuggested() {
		long bar = printerAt("Bar", "192.168.1.10", true, "Beer");
		printerAt("Bar old", "192.168.1.10", false, "Beer");
		printerAt("Office", "192.168.1.99", true);

		assertThat(printerRepository.suggestedTarget(printer(bar))).isEmpty();
	}

	// --- the choice (design D2)

	@Test
	void deleteWithOpenTicketsAsksAndSuggestsTheTarget() throws Exception {
		long old = printerAt("Kitchen old", "192.168.1.106", true, "Pizza");
		for (int i = 0; i < 3; i++) {
			sendOrder(waiter, "1" + i, line(pizza, 1));
		}
		jdbc.sql("UPDATE printer SET active = FALSE WHERE id = ?").param(old).update();
		long kitchen = printerAt("Kitchen", "192.168.1.106", true, "Pizza");

		deleteWith(old, "").andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("open-tickets"))
			.andExpect(jsonPath("$.pending").value(3))
			.andExpect(jsonPath("$.unclear").value(0))
			.andExpect(jsonPath("$.suggestedTarget.id").value(kitchen))
			.andExpect(jsonPath("$.suggestedTarget.name").value("Kitchen"));

		assertThat(printerRepository.findById(old)).isPresent();
		assertThat(jobRepository.countOpen(old).pending()).isEqualTo(3);
	}

	@Test
	void deactivateWithOpenTicketsSuggestsByCategoriesAndChangesNothing() throws Exception {
		long bar = printerAt("Bar", "192.168.1.10", true, "Beer");
		sendOrder(waiter, "12", line(beer, 1));
		printerAt("Bar 2", "192.168.1.11", true, "Beer");

		deactivate(bar, null).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("open-tickets"))
			.andExpect(jsonPath("$.pending").value(1))
			.andExpect(jsonPath("$.suggestedTarget.name").value("Bar 2"));

		assertThat(printer(bar).active()).isTrue();
	}

	@Test
	void withoutAnActiveTargetOnlyDiscardWorks() throws Exception {
		long bar = printerAt("Bar", "192.168.1.10", true, "Beer");
		long id = sendOrder(waiter, "12", line(beer, 1));

		deactivate(bar, null).andExpect(status().isConflict())
			.andExpect(jsonPath("$.suggestedTarget").doesNotExist());
		deactivate(bar, "{\"action\":\"discard\"}").andExpect(status().isOk())
			.andExpect(jsonPath("$.active").value(false));

		assertThat(jobs(id)).singleElement().satisfies(j -> {
			assertThat(j.status()).isEqualTo(PrintJob.Status.FAILED);
			assertThat(j.lastError()).isEqualTo("no active printer");
		});
	}

	// --- redirect (design D4, D5)

	@Test
	void pendingTicketsPrintOnTheTargetWithItsNumbersInOrder() throws Exception {
		var oldFake = fakePrinter();
		var kitchenFake = fakePrinter();
		long old = printerAt("Kitchen old", oldFake.address(), true, "Pizza");
		lastTicketNo(old, 2);
		long first = sendOrder(waiter, "1", line(pizza, 1));
		long second = sendOrder(waiter, "2", line(pizza, 2));
		long kitchen = printerAt("Kitchen", kitchenFake.address(), true);
		lastTicketNo(kitchen, 16);
		assertThat(jobs(first).get(0).content()).startsWith("# KITCHEN OLD 0003");

		deleteWith(old, "openTickets=redirect&target=" + kitchen).andExpect(status().isNoContent());
		worker.deliverDue();

		assertThat(printerRepository.findById(old)).isEmpty();
		assertThat(oldFake.requests).isEmpty();
		List<String> printed = kitchenFake.printedTickets();
		assertThat(printed).hasSize(2);
		assertThat(printed.get(0)).contains("KITCHEN 0017").contains("Table 1").doesNotContain("KITCHEN OLD");
		assertThat(printed.get(1)).contains("KITCHEN 0018").contains("Table 2");
		assertThat(jobs(second).get(0)).satisfies(j -> {
			assertThat(j.printerId()).isEqualTo(kitchen);
			assertThat(j.printerName()).isEqualTo("Kitchen");
			assertThat(j.ticketNo()).isEqualTo(18);
			assertThat(j.status()).isEqualTo(PrintJob.Status.PRINTED);
		});
	}

	@Test
	void retryStateIsResetAndAPendingReprintKeepsItsNumber() throws Exception {
		long old = printerAt("Bar old", OFFLINE, true, "Beer");
		long id = sendOrder(waiter, "12", line(beer, 1));
		worker.deliverDue();
		PrintJob waiting = jobs(id).get(0);
		assertThat(waiting.attempts()).isEqualTo(1);
		jdbc.sql("UPDATE print_job SET status = 'printed' WHERE id = ?").param(waiting.id()).update();
		as(waiter, post("/orders/" + id + "/tickets/" + waiting.id() + "/reprint")
			.header(ch.paynash.pos.common.IdempotencyFilter.HEADER, "r-1")).andExpect(status().isCreated());
		long bar = printerAt("Bar", OFFLINE, true);

		deactivate(old, "{\"action\":\"redirect\",\"target\":" + bar + "}").andExpect(status().isOk());

		PrintJob reprint = jobs(id).getLast();
		assertThat(reprint.kind()).isEqualTo(PrintJob.Kind.REPRINT);
		assertThat(reprint.printerId()).isEqualTo(bar);
		assertThat(reprint.ticketNo()).isEqualTo(1);
		assertThat(reprint.content()).contains("BAR OLD 0001");
		assertThat(printer(old).active()).isFalse();
	}

	@Test
	void redirectedTicketIsSentAgainAsIfNew() throws Exception {
		long old = printerAt("Bar old", OFFLINE, true, "Beer");
		long id = sendOrder(waiter, "12", line(beer, 1));
		worker.deliverDue();
		long bar = printerAt("Bar", OFFLINE, true);

		deleteWith(old, "openTickets=redirect&target=" + bar).andExpect(status().isNoContent());

		assertThat(jobs(id).get(0)).satisfies(j -> {
			assertThat(j.attempts()).isZero();
			assertThat(j.waitingReason()).isNull();
			assertThat(j.nextAttemptAt()).isNull();
			assertThat(j.firstAttemptAt()).isNull();
		});
	}

	@Test
	void unclearTicketMovesWithoutPrintingAndIsReprintedOnTheTarget() throws Exception {
		var oldFake = fakePrinter();
		var barFake = fakePrinter();
		long old = printerAt("Bar old", oldFake.address(), true, "Beer");
		lastTicketNo(old, 41);
		oldFake.answer(FakeEposPrinter.response(false, "EPTR_CUTTER"));
		long id = sendOrder(waiter, "12", line(beer, 1));
		worker.deliverDue();
		PrintJob unclear = jobs(id).get(0);
		assertThat(unclear.status()).isEqualTo(PrintJob.Status.UNCLEAR);
		long bar = printerAt("Bar", barFake.address(), true);
		createStation("station-bar", "5555", bar);
		String station = login("station-bar", "5555");

		deleteWith(old, "openTickets=redirect&target=" + bar).andExpect(status().isNoContent());
		worker.deliverDue();

		assertThat(barFake.requests).isEmpty();
		as(station, get("/station/tickets").param("printerId", String.valueOf(bar)))
			.andExpect(jsonPath("$[0].id").value(unclear.id()))
			.andExpect(jsonPath("$[0].status").value("unclear"))
			.andExpect(jsonPath("$[0].needsResolution").value(true));

		as(station, post("/station/tickets/" + unclear.id() + "/resolve").contentType(MediaType.APPLICATION_JSON)
			.content(json("resolution", "reprint"))).andExpect(status().isOk());
		worker.deliverDue();

		assertThat(barFake.printedTickets()).singleElement()
			.satisfies(t -> assertThat(t).contains("*** REPRINT ***").contains("BAR OLD 0042"));
	}

	@Test
	void stornoOfARedirectedLinePrintsOnTheTarget() throws Exception {
		long old = printerAt("Bar old", OFFLINE, true, "Beer");
		long id = sendOrder(waiter, "12", line(beer, 1));
		long bar = printerAt("Bar", OFFLINE, true);

		deleteWith(old, "openTickets=redirect&target=" + bar).andExpect(status().isNoContent());
		cancel(id, lineId(id, "Lager"));

		assertThat(stornos(id)).extracting(PrintJob::printerName).containsExactly("Bar");
	}

	@Test
	void stornoOfALineAlreadyRoutedToTheTargetPrintsOnceOnTheTarget() throws Exception {
		long old = printerAt("Bar old", OFFLINE, true, "Beer");
		long bar = printerAt("Bar", OFFLINE, true, "Beer");
		long id = sendOrder(waiter, "12", line(beer, 1));
		assertThat(jobs(id)).hasSize(2);

		deactivate(old, "{\"action\":\"redirect\",\"target\":" + bar + "}").andExpect(status().isOk());
		cancel(id, lineId(id, "Lager"));

		assertThat(stornos(id)).extracting(PrintJob::printerName).containsExactly("Bar");
	}

	// --- discard (design D6)

	@Test
	void discardWhenDeactivatingKeepsUnclearTickets() throws Exception {
		long bar = printerAt("Bar", OFFLINE, true, "Beer");
		long first = sendOrder(waiter, "1", line(beer, 1));
		long second = sendOrder(waiter, "2", line(beer, 1));
		long unclear = sendOrder(waiter, "3", line(beer, 1));
		jobRepository.markUnclear(jobs(unclear).get(0).id(), "no answer");

		deactivate(bar, "{\"action\":\"discard\"}").andExpect(status().isOk());

		for (long id : List.of(first, second)) {
			assertThat(jobs(id).get(0).status()).isEqualTo(PrintJob.Status.FAILED);
			assertThat(jobs(id).get(0).lastError()).isEqualTo("no active printer");
			as(waiter, get("/orders/" + id)).andExpect(jsonPath("$.tickets[0].status").value("failed"))
				.andExpect(jsonPath("$.tickets[0].error").value("no active printer"));
		}
		assertThat(jobs(unclear).get(0)).satisfies(j -> {
			assertThat(j.status()).isEqualTo(PrintJob.Status.UNCLEAR);
			assertThat(j.printerId()).isEqualTo(bar);
		});
		assertThat(printer(bar).active()).isFalse();
	}

	@Test
	void discardWhenDeleting() throws Exception {
		long bar = printerAt("Bar", OFFLINE, true, "Beer");
		long id = sendOrder(waiter, "12", line(beer, 1));

		deleteWith(bar, "openTickets=discard").andExpect(status().isNoContent());

		assertThat(printerRepository.findById(bar)).isEmpty();
		as(waiter, get("/orders/" + id)).andExpect(jsonPath("$.tickets[0].status").value("failed"))
			.andExpect(jsonPath("$.tickets[0].error").value("printer was deleted"))
			.andExpect(jsonPath("$.tickets[0].printer").value("Bar"));
	}

	// --- logo (change add-business-logo, design D6)

	@Test
	void redirectedTicketKeepsItsLogoAfterLogoOnTicketsWasTurnedOff() throws Exception {
		String ref = settingsService.replaceLogo(ch.paynash.pos.support.TestImages.png(300, 100)).logoRef();
		jdbc.sql("UPDATE installation_settings SET logo_on_tickets = TRUE").update();
		var barFake = fakePrinter();
		long old = printerAt("Bar old", OFFLINE, true, "Beer");
		long id = sendOrder(waiter, "12", line(beer, 1));
		jdbc.sql("UPDATE installation_settings SET logo_on_tickets = FALSE").update();
		long bar = printerAt("Bar", barFake.address(), true);

		deleteWith(old, "openTickets=redirect&target=" + bar).andExpect(status().isNoContent());
		assertThat(jobs(id).get(0).content()).startsWith("# BAR 0001\n@ " + ref + "\n# Table 12\n");
		worker.deliverDue();

		assertThat(barFake.printedTickets()).singleElement()
			.satisfies(r -> assertThat(r).contains("BAR 0001").contains("<image "));
	}

	@Test
	void redirectedTicketCreatedWithoutLogoStaysWithout() throws Exception {
		settingsService.replaceLogo(ch.paynash.pos.support.TestImages.png(300, 100));
		long old = printerAt("Bar old", OFFLINE, true, "Beer");
		long id = sendOrder(waiter, "12", line(beer, 1));
		jdbc.sql("UPDATE installation_settings SET logo_on_tickets = TRUE").update();
		long bar = printerAt("Bar", OFFLINE, true);

		deleteWith(old, "openTickets=redirect&target=" + bar).andExpect(status().isNoContent());
		assertThat(jobs(id).get(0).content()).startsWith("# BAR 0001\n# Table 12\n").doesNotContain("\n@ ");
	}

	private void cancel(long orderId, long lineId) throws Exception {
		postJson(admin, "/admin/orders/" + orderId + "/lines/" + lineId + "/cancel", json("reason", "mistake"))
			.andExpect(status().isOk());
	}

	private List<PrintJob> stornos(long orderId) {
		return jobs(orderId).stream().filter(j -> j.kind() == PrintJob.Kind.STORNO).toList();
	}

}
