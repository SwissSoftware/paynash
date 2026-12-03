package ch.paynesh.pos.printing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

import ch.paynesh.pos.support.FakeEposPrinter;

/**
 * Spec ticket-printing, "Direct printing only in the restaurant network", for a hosted installation. The scheduler is
 * allowed here ({@code worker-enabled=true}, fast poll), so only {@code pos.printing.direct=false} keeps it away.
 */
@TestPropertySource(properties = { "pos.printing.direct=false", "pos.printing.worker-enabled=true",
		"pos.printing.poll-interval=50ms", "pos.printing.status-interval=50ms" })
class HostedPrintingTest extends PrintingTestSupport {

	@Autowired
	private ApplicationContext context;

	private String admin;

	@BeforeEach
	void login() throws Exception {
		admin = adminToken();
	}

	@Test
	void anOrderKeepsItsTicketQueuedAndNothingIsSentToThePrinter() throws Exception {
		FakeEposPrinter kitchen = fakePrinter();
		printer("Kitchen", kitchen.address(), Station.KITCHEN);
		long pizza = item("Pizzas", "Margherita", Station.KITCHEN);

		long id = sendOrder(waiterToken(), "12", line(pizza, 1));
		Thread.sleep(600);

		assertThat(context.getBeanNamesForType(PrintScheduler.class)).isEmpty();
		assertThat(job(id, Station.KITCHEN).status()).isEqualTo(PrintJob.Status.PENDING);
		assertThat(job(id, Station.KITCHEN).attempts()).isZero();
		assertThat(kitchen.requests).isEmpty();
		assertThat(kitchen.queries).isEmpty();
	}

	@Test
	void testPrintIsRejectedWithoutContactingThePrinter() throws Exception {
		FakeEposPrinter kitchen = fakePrinter();
		long id = printer("Kitchen", kitchen.address(), Station.KITCHEN);

		as(admin, post("/admin/printers/" + id + "/test")).andExpect(status().isConflict())
			.andExpect(jsonPath("$.detail").value(DirectPrinting.TEST_PRINT_OFF));

		assertThat(kitchen.requests).isEmpty();
	}

	@Test
	void printerSearchIsRejectedWithoutSearchingAnyNetwork() throws Exception {
		discoveryTargets.set("192.168.1", List.of(fakePrinter().address()));

		as(admin, post("/admin/printers/discover").contentType(MediaType.APPLICATION_JSON)
			.content(json("network", "192.168.1"))).andExpect(status().isConflict())
			.andExpect(jsonPath("$.detail").value(DirectPrinting.SEARCH_OFF));

		assertThat(discoveryTargets.searched).isEmpty();
	}

	@Test
	void thePrinterListTellsTheAppThatPrintingNeedsADeviceInTheRestaurant() throws Exception {
		as(admin, get("/admin/printers")).andExpect(status().isOk()).andExpect(jsonPath("$.directPrinting").value(false));
	}

}
