package ch.paynesh.pos.printing;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import ch.paynesh.pos.menu.MenuRepository;
import ch.paynesh.pos.support.FakeEposPrinter;
import ch.paynesh.pos.support.IntegrationTest;

public abstract class PrintingTestSupport extends IntegrationTest {

	@Autowired
	protected MenuRepository menu;

	@Autowired
	protected PrinterRepository printerRepository;

	@Autowired
	protected PrintJobRepository jobRepository;

	@Autowired
	protected PrintWorker worker;

	private final List<FakeEposPrinter> fakes = new java.util.ArrayList<>();

	@AfterEach
	void stopFakePrinters() {
		fakes.forEach(FakeEposPrinter::close);
	}

	protected FakeEposPrinter fakePrinter() throws Exception {
		var fake = new FakeEposPrinter();
		fakes.add(fake);
		return fake;
	}

	/**
	 * Test shorthand for "the kitchen printer" and "the bar printer". Items no longer have a type, so a station is just
	 * the set of categories that {@link #item} put into it.
	 */
	protected enum Station {
		KITCHEN, BAR
	}

	private final Map<Station, List<Long>> printersByStation = new EnumMap<>(Station.class);

	private final Map<Station, Set<String>> categoriesByStation = new EnumMap<>(Station.class);

	/** A ticket printer for the categories of {@code station}, now and when {@link #item} adds them later. */
	protected long printer(String name, String address, Station station) {
		long id = printerRepository.insert(name, address, "local_printer", true, false, true);
		printersByStation.computeIfAbsent(station, s -> new ArrayList<>()).add(id);
		for (String category : categoriesByStation.getOrDefault(station, Set.of())) {
			assign(id, category);
		}
		return id;
	}

	/** Assigns {@code category} to the printer (in addition to its other categories). */
	protected void assign(long printerId, String category) {
		jdbc.sql("""
				INSERT INTO printer_category (printer_id, category_id)
				SELECT ?, id FROM category WHERE name = ? ON CONFLICT DO NOTHING""")
			.params(printerId, category)
			.update();
	}

	/** An address where nothing listens, so connecting is refused at once. */
	protected static final String OFFLINE = "127.0.0.1:1";

	protected long item(String category, String name, Station station) {
		long categoryId = menu.findAllCategories()
			.stream()
			.filter(c -> c.name().equals(category))
			.findFirst()
			.map(c -> c.id())
			.orElseGet(() -> menu.insertCategory(category));
		categoriesByStation.computeIfAbsent(station, s -> new LinkedHashSet<>()).add(category);
		for (long printerId : printersByStation.getOrDefault(station, List.of())) {
			assign(printerId, category);
		}
		return menu.insertItem(categoryId, name, 450, null, true, null, 81);
	}

	protected ResultActions as(String token, MockHttpServletRequestBuilder request) throws Exception {
		return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, bearer(token)));
	}

	protected ResultActions postJson(String token, String path, String body) throws Exception {
		return as(token, post(path).contentType(MediaType.APPLICATION_JSON).content(body));
	}

	protected static String line(long itemId, int qty) {
		return json("menuItemId", itemId, "qty", qty);
	}

	protected static String line(long itemId, int qty, String note) {
		return json("menuItemId", itemId, "qty", qty, "note", note);
	}

	/** Sends an order and returns its id. */
	protected long sendOrder(String token, String table, String... lines) throws Exception {
		String body = postJson(token, "/orders", "{\"tableLabel\":\"" + table + "\",\"lines\":["
				+ Arrays.stream(lines).collect(Collectors.joining(",")) + "]}")
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString();
		return ((Number) JsonPath.read(body, "$.id")).longValue();
	}

	protected List<PrintJob> jobs(long orderId) {
		return jobRepository.findByOrder(orderId);
	}

	/** The order's first ticket on a printer of {@code station} (see {@link #printer}). */
	protected PrintJob job(long orderId, Station station) {
		List<Long> ofStation = printersByStation.getOrDefault(station, List.of());
		return jobs(orderId).stream().filter(j -> ofStation.contains(j.printerId())).findFirst().orElseThrow();
	}

	protected long lineId(long orderId, String name) {
		return jdbc.sql("SELECT id FROM order_line WHERE order_id = ? AND name_snapshot = ?")
			.params(orderId, name)
			.query(Long.class)
			.single();
	}

}
