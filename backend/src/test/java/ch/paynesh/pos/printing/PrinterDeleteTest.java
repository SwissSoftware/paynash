package ch.paynesh.pos.printing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ch.paynesh.pos.common.IdempotencyFilter;

/** Spec ticket-printing, "Delete printers" and "Cancellation tickets" (change delete-printers). */
class PrinterDeleteTest extends PrintingTestSupport {

	private String admin;

	private String waiter;

	private long beer;

	private long bar;

	@BeforeEach
	void setUp() throws Exception {
		admin = adminToken();
		waiter = waiterToken();
		beer = item("Beer", "Lager", Station.BAR);
		bar = printerRepository.insert("Bar", OFFLINE, "local_printer", true, false, true);
		assign(bar, "Beer");
	}

	/** An order for table 12 whose tickets count as printed. */
	private long printedOrder(String... lines) throws Exception {
		long id = sendOrder(waiter, "12", lines);
		jdbc.sql("UPDATE print_job SET status = 'printed' WHERE order_id = ?").param(id).update();
		return id;
	}

	private void cancel(long orderId, long lineId) throws Exception {
		postJson(admin, "/admin/orders/" + orderId + "/lines/" + lineId + "/cancel", json("reason", "mistake"))
			.andExpect(status().isOk());
	}

	private List<PrintJob> stornos(long orderId) {
		return jobs(orderId).stream().filter(j -> j.kind() == PrintJob.Kind.STORNO).toList();
	}

	@Test
	void deletesAPrinterAddedByMistake() throws Exception {
		long test = printerRepository.insert("Test", OFFLINE, "local_printer", true, false, true);

		as(admin, delete("/admin/printers/" + test)).andExpect(status().isNoContent());

		as(admin, get("/admin/printers")).andExpect(jsonPath("$.printers[*].name").value(not(hasItem("Test"))));
	}

	@Test
	void aUsedPrinterIsDeletedAndItsTicketsKeepItsName() throws Exception {
		long id = printedOrder(line(beer, 1));

		as(admin, delete("/admin/printers/" + bar)).andExpect(status().isNoContent());

		as(admin, get("/admin/printers")).andExpect(jsonPath("$.printers").isEmpty())
			.andExpect(jsonPath("$.unprintedCategories[*].name").value(hasItem("Beer")));
		as(admin, get("/orders/" + id)).andExpect(jsonPath("$.tickets[0].printer").value("Bar"))
			.andExpect(jsonPath("$.tickets[0].status").value("printed"));
	}

	@Test
	void openTicketsBlockTheDelete() throws Exception {
		long id = sendOrder(waiter, "12", line(beer, 1));

		as(admin, delete("/admin/printers/" + bar)).andExpect(status().isConflict())
			.andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("open ticket")));

		jdbc.sql("UPDATE print_job SET status = 'unclear' WHERE order_id = ?").param(id).update();
		as(admin, delete("/admin/printers/" + bar)).andExpect(status().isConflict());

		jdbc.sql("UPDATE print_job SET resolution = 'printed', resolved_at = now() WHERE order_id = ?").param(id).update();
		as(admin, delete("/admin/printers/" + bar)).andExpect(status().isNoContent());
	}

	/** Asserts that the delete was rejected and the printer and its tickets are unchanged. */
	private void rejected(long id, String query, String field, String message) throws Exception {
		var result = as(admin, delete("/admin/printers/" + bar + "?" + query)).andExpect(status().isConflict())
			.andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString(message)));
		if (field != null) {
			result.andExpect(jsonPath("$.errors." + field).exists());
		}
		assertThat(printerRepository.findById(bar)).isPresent();
		assertThat(jobs(id)).allSatisfy(j -> assertThat(j.printerId()).isEqualTo(bar));
		assertThat(jobRepository.countOpen(bar).any()).isTrue();
	}

	@Test
	void invalidChoicesChangeNothing() throws Exception {
		long id = sendOrder(waiter, "12", line(beer, 1));
		long inactive = printerRepository.insert("Bar old", OFFLINE, "local_printer", true, false, false);

		rejected(id, "openTickets=redirect", "target", "Choose the printer");
		rejected(id, "openTickets=redirect&target=" + bar, "target", "another printer");
		rejected(id, "openTickets=redirect&target=999999", "target", "does not exist");
		rejected(id, "openTickets=redirect&target=" + inactive, "target", "not active");

		jdbc.sql("UPDATE print_job SET status = 'printing' WHERE order_id = ?").param(id).update();
		long bar2 = printerRepository.insert("Bar 2", OFFLINE, "local_printer", true, false, true);
		rejected(id, "openTickets=redirect&target=" + bar2, null, "being printed right now");
		rejected(id, "openTickets=discard", null, "being printed right now");

		jdbc.sql("UPDATE print_job SET status = 'unclear' WHERE order_id = ?").param(id).update();
		rejected(id, "openTickets=discard", "openTickets", "unclear ticket needs a target printer");
		as(admin, delete("/admin/printers/" + bar + "?openTickets=later")).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.openTickets").exists());
	}

	@Test
	void stornoOfALineOfADeletedPrinterGoesToTheCurrentAssignment() throws Exception {
		long id = printedOrder(line(beer, 1));
		as(admin, delete("/admin/printers/" + bar)).andExpect(status().isNoContent());
		long bar2 = printerRepository.insert("Bar 2", OFFLINE, "local_printer", true, false, true);
		assign(bar2, "Beer");

		cancel(id, lineId(id, "Lager"));

		assertThat(stornos(id)).extracting(PrintJob::printerName).containsExactly("Bar 2");
	}

	@Test
	void stornoGoesToTheRemainingPrinterAndTheCurrentAssignment() throws Exception {
		long pass = printerRepository.insert("Pass", OFFLINE, "local_printer", true, false, true);
		assign(pass, "Beer");
		long id = printedOrder(line(beer, 1));
		as(admin, delete("/admin/printers/" + bar)).andExpect(status().isNoContent());
		long bar2 = printerRepository.insert("Bar 2", OFFLINE, "local_printer", true, false, true);
		assign(bar2, "Beer");

		cancel(id, lineId(id, "Lager"));

		assertThat(stornos(id)).extracting(PrintJob::printerName).containsExactly("Bar 2", "Pass");
	}

	@Test
	void aLineThatWasNeverPrintedStillGetsNoStorno() throws Exception {
		long entry = item("Entrance", "Entry fee", Station.KITCHEN);
		long id = printedOrder(line(entry, 1), line(beer, 1));
		as(admin, delete("/admin/printers/" + bar)).andExpect(status().isNoContent());
		long desk = printerRepository.insert("Desk", OFFLINE, "local_printer", true, false, true);
		assign(desk, "Entrance");

		cancel(id, lineId(id, "Entry fee"));

		assertThat(stornos(id)).isEmpty();
	}

	@Test
	void reprintOfADeletedPrintersTicketFails() throws Exception {
		long id = printedOrder(line(beer, 1));
		long original = jobs(id).get(0).id();
		as(admin, delete("/admin/printers/" + bar)).andExpect(status().isNoContent());

		as(waiter, post("/orders/" + id + "/tickets/" + original + "/reprint").header(IdempotencyFilter.HEADER, "r-1"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.status").value("failed"))
			.andExpect(jsonPath("$.error").value("printer was deleted"));
	}

	@Test
	void onlyAdminsDeleteAndUnknownPrintersAreNotFound() throws Exception {
		as(waiter, delete("/admin/printers/" + bar)).andExpect(status().isForbidden());
		as(admin, delete("/admin/printers/999999")).andExpect(status().isNotFound());

		assertThat(printerRepository.findById(bar)).isPresent();
	}

}
