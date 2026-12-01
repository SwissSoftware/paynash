package ch.paynash.pos.printing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ch.paynash.pos.common.IdempotencyFilter;
import ch.paynash.pos.support.FakeEposPrinter;

/** Spec ticket-printing, "Reprint" and "Print status, retry, and failure visibility". */
class ReprintTest extends PrintingTestSupport {

	private String waiter;

	private long pizza;

	private FakeEposPrinter kitchen;

	@BeforeEach
	void setUp() throws Exception {
		waiter = waiterToken();
		pizza = item("Pizzas", "Margherita", Station.KITCHEN);
		kitchen = fakePrinter();
		printer("Kitchen", kitchen.address(), Station.KITCHEN);
	}

	@Test
	void reprintAfterPaperChangePrintsTheSameTicketMarkedReprint() throws Exception {
		long id = unclearKitchenOrder();
		long original = job(id, Station.KITCHEN).id();

		reprint(id, original).andExpect(status().isCreated())
			.andExpect(jsonPath("$.kind").value("reprint"))
			.andExpect(jsonPath("$.status").value("pending"))
			.andExpect(jsonPath("$.reprintOf").value(original));
		worker.deliverDue();

		assertThat(kitchen.requests).last().satisfies(r -> assertThat(r).contains("*** REPRINT ***").contains(
				"1 x Margherita"));
		as(waiter, get("/orders/" + id)).andExpect(jsonPath("$.tickets.length()").value(2))
			.andExpect(jsonPath("$.tickets[0].status").value("unclear"))
			.andExpect(jsonPath("$.tickets[0].reprinted").value(true))
			.andExpect(jsonPath("$.tickets[1].status").value("printed"))
			.andExpect(jsonPath("$.tickets[1].printer").value("Kitchen"));
		as(waiter, get("/orders")).andExpect(jsonPath("$[0].printStatus").value("printed"))
			.andExpect(jsonPath("$[0].printError").doesNotExist());
	}

	@Test
	void printedTicketCanBeReprintedToo() throws Exception {
		long id = sendOrder(waiter, "12", line(pizza, 1));
		worker.deliverDue();

		reprint(id, job(id, Station.KITCHEN).id()).andExpect(status().isCreated());
		worker.deliverDue();

		assertThat(kitchen.requests).hasSize(2);
	}

	@Test
	void reprintOfAReprintIsMarkedOnce() throws Exception {
		long id = unclearKitchenOrder();
		reprint(id, job(id, Station.KITCHEN).id());
		worker.deliverDue();
		long reprinted = jobs(id).getLast().id();

		reprint(id, reprinted).andExpect(status().isCreated());

		assertThat(jobs(id).getLast().content()).startsWith("# *** REPRINT ***\n# KITCHEN 0001\n# Table 12");
	}

	@Test
	void reprintGoesToTheOriginalPrinterAndFailsWhileItIsInactive() throws Exception {
		jdbc.sql("UPDATE printer SET active = false WHERE name = 'Kitchen'").update();
		long id = sendOrder(waiter, "12", line(pizza, 1));
		PrintJob failed = job(id, Station.KITCHEN);
		assertThat(failed.lastError()).isEqualTo("no active printer");

		reprint(id, failed.id()).andExpect(status().isCreated())
			.andExpect(jsonPath("$.status").value("failed"))
			.andExpect(jsonPath("$.error").value("no active printer"));
		jdbc.sql("UPDATE printer SET active = true WHERE name = 'Kitchen'").update();
		reprint(id, failed.id()).andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("pending"));
		worker.deliverDue();

		assertThat(kitchen.requests).singleElement();
	}

	@Test
	void reprintIgnoresLaterAssignmentChanges() throws Exception {
		var pass = fakePrinter();
		long id = sendOrder(waiter, "12", line(pizza, 1));
		worker.deliverDue();
		long passId = printerRepository.insert("Pass", pass.address(), "local_printer", true, false, true);
		jdbc.sql("DELETE FROM printer_category").update();
		assign(passId, "Pizzas");

		reprint(id, job(id, Station.KITCHEN).id()).andExpect(status().isCreated());
		worker.deliverDue();

		assertThat(kitchen.requests).hasSize(2);
		assertThat(pass.requests).isEmpty();
	}

	@Test
	void pendingTicketCannotBeReprinted() throws Exception {
		long id = sendOrder(waiter, "12", line(pizza, 1));

		reprint(id, job(id, Station.KITCHEN).id()).andExpect(status().isConflict());
	}

	@Test
	void ticketMustBelongToTheOrder() throws Exception {
		long id = unclearKitchenOrder();
		long other = sendOrder(waiter, "13", line(pizza, 1));

		reprint(other, job(id, Station.KITCHEN).id()).andExpect(status().isNotFound());
	}

	@Test
	void retriedReprintRequestPrintsOnce() throws Exception {
		long id = unclearKitchenOrder();
		long original = job(id, Station.KITCHEN).id();

		for (int i = 0; i < 2; i++) {
			as(waiter, post("/orders/" + id + "/tickets/" + original + "/reprint").header(IdempotencyFilter.HEADER,
					"reprint-1"))
				.andExpect(status().isCreated());
		}

		assertThat(jobs(id)).hasSize(2);
	}

	@Test
	void needsALogin() throws Exception {
		mvc.perform(post("/orders/1/tickets/1/reprint")).andExpect(status().isUnauthorized());
	}

	// --- logo (change add-business-logo, design D6)

	private String logoOnTickets(boolean on) {
		String ref = settingsService.get().logoRef();
		if (ref == null) {
			ref = settingsService.replaceLogo(ch.paynash.pos.support.TestImages.png(300, 100)).logoRef();
		}
		jdbc.sql("UPDATE installation_settings SET logo_on_tickets = ?").param(on).update();
		return ref;
	}

	@Test
	void reprintKeepsTheLogoAfterLogoOnTicketsWasTurnedOff() throws Exception {
		String ref = logoOnTickets(true);
		long id = sendOrder(waiter, "12", line(pizza, 1));
		worker.deliverDue();
		assertThat(kitchen.printedTickets()).last().satisfies(r -> assertThat(r).contains("<image "));

		logoOnTickets(false);
		reprint(id, job(id, Station.KITCHEN).id()).andExpect(status().isCreated());
		assertThat(jobs(id).getLast().content()).startsWith("# *** REPRINT ***\n# KITCHEN 0001\n@ " + ref + "\n");
		worker.deliverDue();

		assertThat(kitchen.printedTickets()).hasSize(2)
			.last()
			.satisfies(r -> assertThat(r).contains("*** REPRINT ***").contains("<image "));
	}

	@Test
	void ticketWaitingForPaperStaysWithoutLogoWhenTheSwitchIsTurnedOn() throws Exception {
		logoOnTickets(false);
		kitchen.paperEnd(true);
		long id = sendOrder(waiter, "12", line(pizza, 1));
		worker.deliverDue();
		assertThat(job(id, Station.KITCHEN).status()).isEqualTo(PrintJob.Status.PENDING);

		logoOnTickets(true);
		kitchen.paperEnd(false);
		clock.advance(java.time.Duration.ofMinutes(5));
		worker.deliverDue();

		assertThat(job(id, Station.KITCHEN).status()).isEqualTo(PrintJob.Status.PRINTED);
		assertThat(job(id, Station.KITCHEN).content()).doesNotContain("\n@ ");
		assertThat(kitchen.printedTickets()).singleElement()
			.satisfies(r -> assertThat(r).contains("1 x Margherita").doesNotContain("<image"));
	}

	private long unclearKitchenOrder() throws Exception {
		kitchen.answer(FakeEposPrinter.response(false, "EPTR_CUTTER"));
		long id = sendOrder(waiter, "12", line(pizza, 1));
		worker.deliverDue();
		assertThat(job(id, Station.KITCHEN).status()).isEqualTo(PrintJob.Status.UNCLEAR);
		return id;
	}

	private org.springframework.test.web.servlet.ResultActions reprint(long orderId, long ticketId) throws Exception {
		return as(waiter, post("/orders/" + orderId + "/tickets/" + ticketId + "/reprint"));
	}

}
