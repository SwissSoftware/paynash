package ch.paynesh.pos.printing;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.locks.ReentrantLock;

import org.springframework.stereotype.Service;

import ch.paynesh.pos.common.ApiException;

/**
 * Finds Epson printers in one /24 network by asking every address for an empty ePOS-Print document, which prints
 * nothing (add-printer-discovery, design D1, D2). Unicast HTTP only, so it also works from the Docker bridge network.
 */
@Service
public class PrinterDiscovery {

	/** READY: ePOS-Print answers. EPOS_OFF: an Epson web server without ePOS-Print. */
	public enum State {

		READY, EPOS_OFF

	}

	/** {@code hint} explains an ePOS answer that was not a plain success, e.g. another device ID; null otherwise. */
	public record Found(String address, State state, String hint) {
	}

	public record Result(String network, long durationMs, List<Found> printers) {
	}

	static final int PARALLEL = 64;

	static final Duration CONNECT_TIMEOUT = Duration.ofMillis(400);

	static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(2);

	/** The printer's own ePOS timeout; below the request timeout so it answers in time. */
	static final int EPOS_TIMEOUT_MS = 1000;

	private final HttpClient http = EposClient.httpClient(CONNECT_TIMEOUT);

	private final DiscoveryTargets targets;

	private final ReentrantLock running = new ReentrantLock();

	public PrinterDiscovery(DiscoveryTargets targets) {
		this.targets = targets;
	}

	/** Searches {@code network} (first three octets); only one search runs at a time. */
	public Result search(String network) {
		if (!running.tryLock()) {
			throw ApiException.conflict("A search is already running");
		}
		try {
			long start = System.nanoTime();
			List<Found> found = probeAll(targets.hosts(network));
			return new Result(network, Duration.ofNanos(System.nanoTime() - start).toMillis(), found);
		}
		finally {
			running.unlock();
		}
	}

	/** The printers among {@code hosts}, in the order of {@code hosts}. */
	List<Found> probeAll(List<String> hosts) {
		var limit = new Semaphore(PARALLEL);
		try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
			List<Future<Optional<Found>>> results = new ArrayList<>();
			for (String host : hosts) {
				results.add(executor.submit(() -> {
					limit.acquire();
					try {
						return probe(host);
					}
					finally {
						limit.release();
					}
				}));
			}
			List<Found> found = new ArrayList<>();
			for (Future<Optional<Found>> result : results) {
				try {
					result.get().ifPresent(found::add);
				}
				catch (ExecutionException ex) {
					// A probe that failed unexpectedly is simply not a printer.
				}
			}
			return found;
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			return List.of();
		}
	}

	Optional<Found> probe(String host) {
		HttpResponse<String> response = send(HttpRequest
			.newBuilder(URI.create("http://" + host + "/cgi-bin/epos/service.cgi?devid=local_printer&timeout="
					+ EPOS_TIMEOUT_MS))
			.timeout(REQUEST_TIMEOUT)
			.header("Content-Type", "text/xml; charset=utf-8")
			.header("SOAPAction", "\"\"")
			.POST(HttpRequest.BodyPublishers.ofString(EposClient.EMPTY_DOCUMENT, StandardCharsets.UTF_8))
			.build());
		if (response == null) {
			return Optional.empty();
		}
		if (response.statusCode() == 200) {
			EposClient.Result answer = EposClient.parse(response.body());
			if (answer instanceof EposClient.Result.Unclear(String error) && EposClient.NO_ANSWER.equals(error)) {
				// Not an ePOS answer: some other web server.
				return Optional.empty();
			}
			return Optional.of(new Found(host, State.READY, hint(answer)));
		}
		if (response.statusCode() == 404 && isEpsonWebServer(host, response)) {
			return Optional.of(new Found(host, State.EPOS_OFF, null));
		}
		return Optional.empty();
	}

	private static String hint(EposClient.Result answer) {
		if (answer instanceof EposClient.Result.Printed) {
			return null;
		}
		if (answer instanceof EposClient.Result.Failed(String error) && error.startsWith("device ID")) {
			return "The device ID is not local_printer; check it in the printer's web configuration";
		}
		return answer.error();
	}

	/**
	 * Whether the address runs Epson's web configuration. The 404 of the ePOS path does not always name the server,
	 * so the start page is checked as well (design D1, Risks).
	 */
	private boolean isEpsonWebServer(String host, HttpResponse<String> notFound) {
		if (mentionsEpson(notFound)) {
			return true;
		}
		HttpResponse<String> page = send(HttpRequest.newBuilder(URI.create("http://" + host + "/"))
			.timeout(REQUEST_TIMEOUT)
			.GET()
			.build());
		return page != null && mentionsEpson(page);
	}

	private static boolean mentionsEpson(HttpResponse<String> response) {
		String server = response.headers().firstValue("Server").orElse("");
		String location = response.headers().firstValue("Location").orElse("");
		String body = response.body() == null ? "" : response.body();
		return (server + " " + location + " " + body).toUpperCase(Locale.ROOT).contains("EPSON");
	}

	private HttpResponse<String> send(HttpRequest request) {
		try {
			return http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		}
		catch (IOException | IllegalArgumentException ex) {
			return null;
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			return null;
		}
	}

}
