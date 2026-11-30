package ch.paynash.pos.printing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import ch.paynash.pos.support.FakeEposPrinter;

/** Spec ticket-printing, "Find printers in the network" and "Network searched for printers". */
class PrinterDiscoveryAdminTest extends PrintingTestSupport {

	private String admin;

	@BeforeEach
	void login() throws Exception {
		admin = adminToken();
	}

	private ResultActions discover(String token, String body, String forwardedFor) throws Exception {
		var request = post("/admin/printers/discover").contentType(MediaType.APPLICATION_JSON).content(body);
		if (forwardedFor != null) {
			request.header("X-Forwarded-For", forwardedFor);
		}
		return as(token, request);
	}

	@Test
	void listsReadyOffAndConfiguredPrintersOfTheAdminsNetworkInOrder() throws Exception {
		FakeEposPrinter ready = fakePrinter();
		FakeEposPrinter off = fakePrinter();
		off.eposOff(true);
		FakeEposPrinter bar = fakePrinter();
		postJson(admin, "/admin/printers", json("name", "Bar", "address", "http://" + bar.address() + "/",
				"printsTickets", false)).andExpect(status().isCreated());
		discoveryTargets.set("192.168.1", List.of(ready.address(), off.address(), "127.0.0.1:1", bar.address()));

		discover(admin, "{}", "192.168.1.23").andExpect(status().isOk())
			.andExpect(jsonPath("$.network").value("192.168.1"))
			.andExpect(jsonPath("$.durationMs").isNumber())
			.andExpect(jsonPath("$.printers[*].address").value(contains(ready.address(), off.address(), bar.address())))
			.andExpect(jsonPath("$.printers[*].state").value(contains("READY", "EPOS_OFF", "READY")))
			.andExpect(jsonPath("$.printers[0].configuredPrinter").isEmpty())
			.andExpect(jsonPath("$.printers[2].configuredPrinter.name").value("Bar"));

		assertThat(ready.printedTickets()).allSatisfy(t -> assertThat(t).doesNotContain("<text").doesNotContain("<cut"));
	}

	@Test
	void anEnteredNetworkIsSearchedInsteadOfTheAdminsOne() throws Exception {
		discover(admin, json("network", "10.0.5"), "192.168.1.23").andExpect(status().isOk())
			.andExpect(jsonPath("$.network").value("10.0.5"))
			.andExpect(jsonPath("$.printers").isEmpty());

		assertThat(discoveryTargets.searched).containsExactly("10.0.5");
	}

	@Test
	void aPublicNetworkOrAnUnknownDeviceNetworkSearchesNothing() throws Exception {
		discover(admin, json("network", "8.8.8"), "192.168.1.23").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.network").exists());
		// MockMvc connects from 127.0.0.1: without an entered network the server cannot tell the admin's network.
		discover(admin, "{}", null).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.network").value("Enter the network to search, e.g. 192.168.1"));

		assertThat(discoveryTargets.searched).isEmpty();
	}

	@Test
	void onlyOneSearchRunsAtATime() throws Exception {
		FakeEposPrinter slow = fakePrinter();
		slow.answer(new FakeEposPrinter.Answer(200, FakeEposPrinter.SUCCESS, Duration.ofMillis(1500)));
		discoveryTargets.set("192.168.1", List.of(slow.address()));

		var first = CompletableFuture.supplyAsync(() -> {
			try {
				return discover(admin, "{}", "192.168.1.23").andReturn().getResponse().getStatus();
			}
			catch (Exception ex) {
				throw new IllegalStateException(ex);
			}
		});
		while (slow.requests.isEmpty()) {
			Thread.sleep(10);
		}
		discover(admin, "{}", "192.168.1.23").andExpect(status().isConflict());

		assertThat(first.get()).isEqualTo(200);
	}

	@Test
	void onlyAdminsSearch() throws Exception {
		discover(waiterToken(), "{}", "192.168.1.23").andExpect(status().isForbidden());
		mvc.perform(post("/admin/printers/discover").contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isUnauthorized());

		assertThat(discoveryTargets.searched).isEmpty();
	}

	@Test
	void configuredAddressesAreComparedWithoutSchemeSlashAndPort80() {
		assertThat(PrinterAdminController.host("http://192.168.1.50/")).isEqualTo("192.168.1.50");
		assertThat(PrinterAdminController.host(" 192.168.1.50:80 ")).isEqualTo("192.168.1.50");
		assertThat(PrinterAdminController.host("192.168.1.50:8080")).isEqualTo("192.168.1.50:8080");
	}

}
