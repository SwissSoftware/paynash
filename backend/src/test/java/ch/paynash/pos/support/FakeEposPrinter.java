package ch.paynash.pos.support;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntFunction;

import com.sun.net.httpserver.HttpServer;

/**
 * An Epson printer's ePOS-Print endpoint on localhost. Answers success unless told otherwise and records every
 * request body. Faults can be injected: slow answers, paper end, and connections dropped before or after the ticket
 * was read (harden-printing-for-events D11). Like the real printer, it does not answer requests that ask for a
 * protocol upgrade (fix-epos-http-version D2).
 */
public class FakeEposPrinter implements AutoCloseable {

	public record Answer(int status, String body, Duration delay) {
	}

	/** A broken connection: before the printer read the ticket, or after it read (and maybe printed) it. */
	public enum Fault {

		NONE, DROP_BEFORE_READ, DROP_AFTER_READ

	}

	public static final String SUCCESS = response(true, "");

	public final List<String> requests = new CopyOnWriteArrayList<>();

	public final List<String> queries = new CopyOnWriteArrayList<>();

	/** The headers of every request that reached the printer, including ones it refused. */
	public final List<Map<String, List<String>>> headers = new CopyOnWriteArrayList<>();

	/** Requests the printer answered with success, i.e. tickets that came out. */
	private final List<String> printed = new CopyOnWriteArrayList<>();

	private volatile boolean paperEnd;

	/** ePOS-Print disabled: the ePOS path answers 404 like the real printer (add-printer-discovery). */
	private volatile boolean eposOff;

	private volatile Runnable onRequest = () -> {
	};

	/** Requests the printer may have printed: everything it read except explicit "nothing printed" answers. */
	private final List<String> possiblyPrinted = new CopyOnWriteArrayList<>();

	private final AtomicInteger requestCount = new AtomicInteger();

	/** Decides the fault for the n-th request (1-based). */
	private volatile IntFunction<Fault> faults = n -> Fault.NONE;

	private final ConcurrentLinkedDeque<Answer> answers = new ConcurrentLinkedDeque<>();

	private final HttpServer server;

	public FakeEposPrinter() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/cgi-bin/epos/service.cgi", exchange -> {
			headers.add(Map.copyOf(exchange.getRequestHeaders()));
			// Like EPSON-HTTP/1.0: a request asking for a protocol switch (e.g. h2c) gets no answer at all.
			if (exchange.getRequestHeaders().containsKey("Upgrade")) {
				exchange.close();
				return;
			}
			if (eposOff) {
				exchange.getRequestBody().readAllBytes();
				exchange.sendResponseHeaders(404, -1);
				exchange.close();
				return;
			}
			Fault fault = faults.apply(requestCount.incrementAndGet());
			if (fault == Fault.DROP_BEFORE_READ) {
				exchange.close();
				return;
			}
			String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
			requests.add(request);
			if (fault == Fault.DROP_AFTER_READ) {
				possiblyPrinted.add(request);
				exchange.close();
				return;
			}
			queries.add(exchange.getRequestURI().getRawQuery());
			onRequest.run();
			// Like the real printer, malformed documents and images are rejected before anything prints.
			Answer answer = !valid(request) ? new Answer(200, response(false, "SchemaError"), Duration.ZERO)
					: paperEnd ? new Answer(200, response(false, "EPTR_REC_EMPTY"), Duration.ZERO)
					: answers.isEmpty() ? new Answer(200, SUCCESS, Duration.ZERO) : answers.poll();
			if (answer.status() == 200 && answer.body().contains("success=\"true\"")) {
				printed.add(request);
			}
			if (!(answer.body().contains("EPTR_REC_EMPTY") || answer.body().contains("EPTR_COVER_OPEN"))) {
				possiblyPrinted.add(request);
			}
			try {
				Thread.sleep(answer.delay());
			}
			catch (InterruptedException ex) {
				Thread.currentThread().interrupt();
			}
			byte[] body = answer.body().getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().add("Content-Type", "text/xml; charset=utf-8");
			exchange.sendResponseHeaders(answer.status(), body.length == 0 ? -1 : body.length);
			try (OutputStream out = exchange.getResponseBody()) {
				out.write(body);
			}
			catch (IOException ex) {
				// The client gave up waiting.
			}
		});
		// Epson's web configuration; its page names the printer model.
		server.createContext("/", exchange -> {
			byte[] page = "<html><head><title>EPSON TM-m30III</title></head></html>".getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().add("Content-Type", "text/html");
			exchange.sendResponseHeaders(200, page.length);
			try (OutputStream out = exchange.getResponseBody()) {
				out.write(page);
			}
		});
		server.start();
	}

	/** While on, the ePOS path answers 404 without server name, as when ePOS-Print is disabled. */
	public void eposOff(boolean on) {
		eposOff = on;
	}

	/** host:port, as entered in the printer configuration. */
	public String address() {
		return "127.0.0.1:" + server.getAddress().getPort();
	}

	/** While on, every request is answered with paper end. */
	public void paperEnd(boolean on) {
		paperEnd = on;
	}

	/** Runs when a request arrives, before it is answered. */
	public void onRequest(Runnable action) {
		onRequest = action;
	}

	public List<String> printedTickets() {
		return List.copyOf(printed);
	}

	public List<String> possiblyPrintedTickets() {
		return List.copyOf(possiblyPrinted);
	}

	/** Sets the fault for every following request, by its number since the printer started (1-based). */
	public void faults(IntFunction<Fault> plan) {
		faults = plan;
	}

	public void fault(Fault fault) {
		faults = n -> fault;
	}

	public void answer(String body) {
		answers.add(new Answer(200, body, Duration.ZERO));
	}

	public void answer(Answer answer) {
		answers.add(answer);
	}

	/**
	 * Whether the request is well-formed XML and every {@code <image mode="mono">} carries exactly
	 * ceil(width / 8) * height bytes.
	 */
	static boolean valid(String request) {
		try {
			var factory = javax.xml.parsers.DocumentBuilderFactory.newInstance();
			factory.setNamespaceAware(true);
			var images = factory.newDocumentBuilder()
				.parse(new org.xml.sax.InputSource(new java.io.StringReader(request)))
				.getElementsByTagNameNS("*", "image");
			for (int i = 0; i < images.getLength(); i++) {
				var image = (org.w3c.dom.Element) images.item(i);
				int w = Integer.parseInt(image.getAttribute("width"));
				int h = Integer.parseInt(image.getAttribute("height"));
				byte[] data = java.util.Base64.getDecoder().decode(image.getTextContent());
				if (!"mono".equals(image.getAttribute("mode")) || w < 1 || w > 576 || h < 1
						|| data.length != (w + 7) / 8 * h) {
					return false;
				}
			}
			return true;
		}
		catch (Exception ex) {
			return false;
		}
	}

	/** An ePOS-Print response as the TM-m30III sends it. */
	public static String response(boolean success, String code) {
		return """
				<?xml version="1.0" encoding="utf-8"?>
				<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body>\
				<response success="%s" code="%s" status="251658262" battery="0" \
				xmlns="http://www.epson-pos.com/schemas/2011/03/epos-print"></response></s:Body></s:Envelope>"""
			.formatted(success, code);
	}

	@Override
	public void close() {
		server.stop(0);
	}

}
