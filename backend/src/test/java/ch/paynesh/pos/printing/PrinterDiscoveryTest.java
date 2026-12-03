package ch.paynesh.pos.printing;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

import ch.paynesh.pos.printing.PrinterDiscovery.Found;
import ch.paynesh.pos.printing.PrinterDiscovery.State;
import ch.paynesh.pos.support.FakeEposPrinter;

/** How the printer search classifies the answers of each address (add-printer-discovery, design D1). */
class PrinterDiscoveryTest {

	private final PrinterDiscovery discovery = new PrinterDiscovery(new DiscoveryTargets());

	private final List<AutoCloseable> servers = new java.util.ArrayList<>();

	@AfterEach
	void stop() throws Exception {
		for (AutoCloseable s : servers) {
			s.close();
		}
	}

	private FakeEposPrinter printer() throws IOException {
		var fake = new FakeEposPrinter();
		servers.add(fake);
		return fake;
	}

	/** Some other device's web server: answers every path with {@code status} and an HTML page. */
	private String otherWebServer(int status) throws IOException {
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/", exchange -> {
			exchange.getRequestBody().readAllBytes();
			byte[] page = "<html><title>Router</title></html>".getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(status, page.length);
			try (OutputStream out = exchange.getResponseBody()) {
				out.write(page);
			}
		});
		server.start();
		servers.add(() -> server.stop(0));
		return "127.0.0.1:" + server.getAddress().getPort();
	}

	@Test
	void classifiesEveryKindOfAnswerAndKeepsTheOrder() throws Exception {
		var ready = printer();
		var otherDevice = printer();
		otherDevice.answer(FakeEposPrinter.response(false, "DeviceNotFound"));
		var eposOff = printer();
		eposOff.eposOff(true);
		String router = otherWebServer(200);
		String laptop = otherWebServer(404);

		List<Found> found = discovery.probeAll(List.of(ready.address(), router, otherDevice.address(), "127.0.0.1:1",
				eposOff.address(), laptop));

		assertThat(found).containsExactly(new Found(ready.address(), State.READY, null),
				new Found(otherDevice.address(), State.READY,
						"The device ID is not local_printer; check it in the printer's web configuration"),
				new Found(eposOff.address(), State.EPOS_OFF, null));
	}

	@Test
	void printsNothing() throws Exception {
		var ready = printer();

		discovery.probeAll(List.of(ready.address()));

		assertThat(ready.requests).singleElement().satisfies(r -> {
			assertThat(r).doesNotContain("<text").doesNotContain("<cut").doesNotContain("<feed");
			assertThat(r).contains("<epos-print");
		});
		assertThat(ready.queries).singleElement().asString().contains("devid=local_printer");
	}

	@Test
	void anUnusedNetworkIsSearchedQuickly() {
		// Nothing listens on these ports: every probe fails at once, in parallel.
		List<String> hosts = java.util.stream.IntStream.rangeClosed(1, 254).mapToObj(i -> "127.0.0.1:" + i).toList();
		long start = System.nanoTime();

		assertThat(discovery.probeAll(hosts)).isEmpty();
		assertThat((System.nanoTime() - start) / 1_000_000).isLessThan(5000);
	}

	@Test
	void theDefaultTargetsAreTheWholeNetwork() {
		assertThat(new DiscoveryTargets().hosts("192.168.1")).hasSize(254)
			.startsWith("192.168.1.1", "192.168.1.2")
			.endsWith("192.168.1.254");
	}

}
