package ch.paynash.pos.settings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Path;
import java.util.EnumSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import com.jayway.jsonpath.JsonPath;

import ch.paynash.pos.staff.Role;
import ch.paynash.pos.support.IntegrationTest;
import ch.paynash.pos.support.TestImages;

/** Business details (spec venue-mode) and features, templates, terms (spec business-features). */
class SettingsControllerTest extends IntegrationTest {

	private static final String RESTAURANT_WITHOUT_INVOICES = """
			{"tables":true,"stations":true,"customers":true,"invoices":false,"sales-report":false}""";

	@Autowired
	TransactionTemplate tx;

	@Test
	void everyLoggedInUserReadsTheSettings() throws Exception {
		String waiter = waiterToken();
		mvc.perform(get("/settings").header(HttpHeaders.AUTHORIZATION, bearer(waiter)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.template").value("event"))
			.andExpect(jsonPath("$.features.tables").value(true))
			.andExpect(jsonPath("$.features.stations").value(true))
			.andExpect(jsonPath("$.features.customers").value(false))
			.andExpect(jsonPath("$.features.invoices").value(false))
			.andExpect(jsonPath("$.features['sales-report']").value(false))
			.andExpect(jsonPath("$.terms.waiter").value("Waiter"))
			.andExpect(jsonPath("$.vatEnabled").value(false));
	}

	@Test
	void adminSavesBusinessDetails() throws Exception {
		String admin = adminToken();
		save(admin, """
				{"businessName":"Kosmetik Aurora","street":"Bahnhofstrasse 1","postalCode":"3000","city":"Bern",
				 "phone":"031 123 45 67","iban":"CH93 0076 2011 6238 5295 7","vatEnabled":true,
				 "vatUid":"che-116.281.710 mwst"}""")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.businessName").value("Kosmetik Aurora"))
			.andExpect(jsonPath("$.iban").value("CH9300762011623852957"))
			.andExpect(jsonPath("$.vatUid").value("CHE-116.281.710 MWST"));
	}

	@Test
	void invalidIbanAndUidAreRejected() throws Exception {
		String admin = adminToken();
		save(admin, """
				{"businessName":"Aurora","iban":"CH00 1234","vatEnabled":true,"vatUid":"CHE-116.281.711 MWST"}""")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.iban").exists())
			.andExpect(jsonPath("$.errors.vatUid").exists());
		assertThat(settingsService.get().vatEnabled()).isFalse();
	}

	@Test
	void vatWithoutUidIsRejected() throws Exception {
		String admin = adminToken();
		save(admin, "{\"businessName\":\"Aurora\",\"vatEnabled\":true}").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.vatUid").value("A VAT number is required when VAT is turned on"));
	}

	@Test
	void invoicesRequireTheAddress() throws Exception {
		String admin = adminToken();
		template(admin, "salon").andExpect(status().isOk());
		save(admin, "{\"businessName\":\"Aurora\",\"vatEnabled\":false}").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.street").value("Street is required while invoices are on"))
			.andExpect(jsonPath("$.errors.postalCode").exists())
			.andExpect(jsonPath("$.errors.city").exists());
	}

	@Test
	void waiterCannotChangeSettings() throws Exception {
		String waiter = waiterToken();
		save(waiter, "{\"businessName\":\"Aurora\",\"vatEnabled\":false}").andExpect(status().isForbidden());
		features(waiter, RESTAURANT_WITHOUT_INVOICES).andExpect(status().isForbidden());
		terms(waiter, "Staff", "Services", "Confirm").andExpect(status().isForbidden());
		template(waiter, "salon").andExpect(status().isForbidden());
	}

	// --- features (spec business-features)

	@Test
	void adminSwitchesFeaturesAndTheTemplateIsKept() throws Exception {
		String admin = adminToken();
		features(admin, RESTAURANT_WITHOUT_INVOICES).andExpect(status().isOk())
			.andExpect(jsonPath("$.features.customers").value(true))
			.andExpect(jsonPath("$.template").value("event"));
		assertThat(settingsService.features()).containsExactlyInAnyOrder(Feature.TABLES, Feature.STATIONS,
				Feature.CUSTOMERS);
	}

	/** Spec business-features, "Sales report needs invoices": scenario "Invoices without customers". */
	@Test
	void invoicesWithoutCustomersAreAccepted() throws Exception {
		String admin = adminToken();
		template(admin, "counter").andExpect(status().isOk());
		features(admin, """
				{"tables":false,"stations":false,"customers":false,"invoices":true,"sales-report":true}""")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.features.customers").value(false));
		assertThat(settingsService.features()).containsExactlyInAnyOrder(Feature.INVOICES, Feature.SALES_REPORT);
	}

	@Test
	void invoicesCannotBeSwitchedOffWhileTheReportIsOn() throws Exception {
		String admin = adminToken();
		template(admin, "salon").andExpect(status().isOk());
		features(admin, """
				{"tables":false,"stations":false,"customers":true,"invoices":false,"sales-report":true}""")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value("Switch off sales-report first, because it needs invoices"));
	}

	@Test
	void salesReportNeedsInvoices() throws Exception {
		String admin = adminToken();
		features(admin, """
				{"tables":true,"stations":true,"customers":true,"invoices":false,"sales-report":true}""")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value("The feature sales-report needs invoices; switch on invoices as well"))
			.andExpect(jsonPath("$.errors['sales-report']").exists());
	}

	@Test
	void everyFeatureMustBeListed() throws Exception {
		String admin = adminToken();
		features(admin, "{\"tables\":true,\"coffee\":true}").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.coffee").value("Unknown feature"))
			.andExpect(jsonPath("$.errors.stations").value("Required"));
	}

	@Test
	void featuresCanChangeAfterOrdersExist() throws Exception {
		String admin = adminToken();
		long staff = jdbc.sql("SELECT id FROM staff").query(Long.class).single();
		jdbc.sql("INSERT INTO orders (table_label, sent_by, sent_at) VALUES ('12', ?, now())").param(staff).update();
		template(admin, "salon").andExpect(status().isOk());
		assertThat(settingsService.features()).containsExactlyInAnyOrder(Feature.CUSTOMERS, Feature.INVOICES,
				Feature.SALES_REPORT);
		assertThat(jdbc.sql("SELECT table_label FROM orders").query(String.class).single()).isEqualTo("12");
	}

	// --- templates and terms

	@Test
	void templatesSetFeaturesAndTerms() throws Exception {
		String admin = adminToken();
		template(admin, "salon").andExpect(status().isOk())
			.andExpect(jsonPath("$.template").value("salon"))
			.andExpect(jsonPath("$.features.tables").value(false))
			.andExpect(jsonPath("$.features.invoices").value(true))
			.andExpect(jsonPath("$.terms.waiter").value("Staff"))
			.andExpect(jsonPath("$.terms.items").value("Services"))
			.andExpect(jsonPath("$.terms.send").value("Confirm"));
		template(admin, "counter").andExpect(status().isOk())
			.andExpect(jsonPath("$.features.customers").value(false))
			.andExpect(jsonPath("$.features.tables").value(false));
		template(admin, "restaurant").andExpect(status().isOk())
			.andExpect(jsonPath("$.features.tables").value(true))
			.andExpect(jsonPath("$.features['sales-report']").value(true));
		assertThat(settingsService.features()).isEqualTo(EnumSet.allOf(Feature.class));
	}

	@Test
	void customCannotBeApplied() throws Exception {
		String admin = adminToken();
		template(admin, "custom").andExpect(status().isBadRequest());
	}

	/** Spec business-features, "Business templates": scenario "Adjust a template". */
	@Test
	void adjustingATemplateKeepsIt() throws Exception {
		String admin = adminToken();
		template(admin, "salon").andExpect(status().isOk());
		features(admin, """
				{"tables":true,"stations":false,"customers":true,"invoices":true,"sales-report":true}""")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.features.tables").value(true))
			.andExpect(jsonPath("$.template").value("salon"))
			.andExpect(jsonPath("$.terms.waiter").value("Staff"));
	}

	/** Spec business-features, "Business templates": scenario "Apply the active template again". */
	@Test
	void applyingTheActiveTemplateAgainResetsIt() throws Exception {
		String admin = adminToken();
		template(admin, "salon").andExpect(status().isOk());
		features(admin, """
				{"tables":true,"stations":false,"customers":true,"invoices":true,"sales-report":true}""")
			.andExpect(status().isOk());
		terms(admin, "Team", "Leistungen", "Bestätigen").andExpect(status().isOk());
		template(admin, "salon").andExpect(status().isOk())
			.andExpect(jsonPath("$.template").value("salon"))
			.andExpect(jsonPath("$.features.tables").value(false))
			.andExpect(jsonPath("$.terms.waiter").value("Staff"))
			.andExpect(jsonPath("$.terms.items").value("Services"));
		assertThat(settingsService.features()).containsExactlyInAnyOrder(Feature.CUSTOMERS, Feature.INVOICES,
				Feature.SALES_REPORT);
	}

	/** Spec business-features, "Business templates": scenario "Rename a term after applying a template". */
	@Test
	void adminRenamesTerms() throws Exception {
		String admin = adminToken();
		template(admin, "salon").andExpect(status().isOk());
		terms(admin, " Team ", "Leistungen", "Bestätigen").andExpect(status().isOk())
			.andExpect(jsonPath("$.terms.waiter").value("Team"))
			.andExpect(jsonPath("$.terms.items").value("Leistungen"))
			.andExpect(jsonPath("$.terms.send").value("Bestätigen"))
			.andExpect(jsonPath("$.template").value("salon"));
	}

	@Test
	void emptyOrLongTermsAreRejected() throws Exception {
		String admin = adminToken();
		terms(admin, "Staff", " ", "x".repeat(31)).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.items").value("Required"))
			.andExpect(jsonPath("$.errors.send").value("At most 30 characters"));
		assertThat(settingsService.get().terms()).isEqualTo(Terms.DEFAULT);
	}

	/** A feature change waits for an order being sent, so an order never sees half-changed features (design D3). */
	@Test
	void featureChangeWaitsForAnOrderBeingSent() throws Exception {
		long staff = createStaff("anna", Role.WAITER, "4711");
		var orderLocked = new CountDownLatch(1);
		var release = new CountDownLatch(1);
		var send = CompletableFuture.runAsync(() -> tx.executeWithoutResult(s -> {
			settingsService.lockFeaturesForOrder();
			jdbc.sql("INSERT INTO orders (table_label, sent_by, sent_at) VALUES ('12', ?, now())")
				.param(staff)
				.update();
			orderLocked.countDown();
			await(release);
		}));
		assertThat(orderLocked.await(5, TimeUnit.SECONDS)).isTrue();
		var change = CompletableFuture.supplyAsync(() -> settingsService.applyTemplate(Template.SALON));
		Thread.sleep(300);
		assertThat(change).isNotDone();
		release.countDown();
		send.get(5, TimeUnit.SECONDS);
		assertThat(change.get(5, TimeUnit.SECONDS).template()).isEqualTo(Template.SALON);
	}

	@Test
	void adminUploadsReplacesAndRemovesTheLogoAndOldFilesStay() throws Exception {
		String admin = adminToken();
		String first = logoUrl(uploadLogo(admin, TestImages.image(400, 200, "png")).andExpect(status().isOk()));
		assertThat(first).matches("/logos/[0-9a-f]{32}\\.png");
		mvc.perform(get("/settings").header(HttpHeaders.AUTHORIZATION, bearer(admin)))
			.andExpect(jsonPath("$.logoUrl").value(first))
			.andExpect(jsonPath("$.logoOnReceipts").value(false))
			.andExpect(jsonPath("$.logoOnTickets").value(false));

		String second = logoUrl(uploadLogo(admin, TestImages.image(300, 300, "jpg")).andExpect(status().isOk()));
		assertThat(second).isNotEqualTo(first);
		assertThat(logoFile(first)).exists();

		mvc.perform(delete("/admin/settings/logo").header(HttpHeaders.AUTHORIZATION, bearer(admin)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.logoUrl").doesNotExist());
		assertThat(settingsService.get().logoRef()).isNull();
		assertThat(logoFile(first)).exists();
		assertThat(logoFile(second)).exists();
		mvc.perform(get(second)).andExpect(status().isOk());
	}

	@Test
	void rejectedLogoKeepsTheCurrentOne() throws Exception {
		String admin = adminToken();
		String before = logoUrl(uploadLogo(admin, TestImages.image(200, 100, "png")));
		byte[] pdf = "%PDF-1.4\n%%EOF".getBytes();

		uploadLogo(admin, pdf).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.file").value("Only JPEG, PNG and WebP images are accepted"));
		uploadLogo(admin, java.util.Arrays.copyOf(TestImages.image(100, 100, "png"), 7 * 1024 * 1024))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.file").value("Image must be at most 5 MB"));

		assertThat("/logos/" + settingsService.get().logoRef()).isEqualTo(before);
	}

	@Test
	void staffCannotUploadOrRemoveTheLogo() throws Exception {
		String waiter = waiterToken();
		uploadLogo(waiter, TestImages.image(100, 100, "png")).andExpect(status().isForbidden());
		mvc.perform(delete("/admin/settings/logo").header(HttpHeaders.AUTHORIZATION, bearer(waiter)))
			.andExpect(status().isForbidden());
	}

	@Test
	void logoSwitchesAreSavedAndKeptWhenMissing() throws Exception {
		String admin = adminToken();
		assertThat(settingsService.get().has(Feature.INVOICES)).isFalse();
		save(admin, """
				{"businessName":"Festival","vatEnabled":false,"logoOnTickets":true}""").andExpect(status().isOk())
			.andExpect(jsonPath("$.logoOnTickets").value(true))
			.andExpect(jsonPath("$.logoOnReceipts").value(false));
		save(admin, """
				{"businessName":"Festival","vatEnabled":false,"logoOnReceipts":true}""").andExpect(status().isOk())
			.andExpect(jsonPath("$.logoOnTickets").value(true))
			.andExpect(jsonPath("$.logoOnReceipts").value(true));
		save(admin, "{\"businessName\":\"Festival 2\",\"vatEnabled\":false}").andExpect(status().isOk())
			.andExpect(jsonPath("$.logoOnTickets").value(true))
			.andExpect(jsonPath("$.logoOnReceipts").value(true));
		save(admin, """
				{"businessName":"Festival","vatEnabled":false,"logoOnReceipts":false,"logoOnTickets":false}""")
			.andExpect(jsonPath("$.logoOnTickets").value(false))
			.andExpect(jsonPath("$.logoOnReceipts").value(false));
	}

	private ResultActions uploadLogo(String token, byte[] data) throws Exception {
		return mvc.perform(multipart("/admin/settings/logo")
			.file(new MockMultipartFile("file", "logo", "application/octet-stream", data))
			.header(HttpHeaders.AUTHORIZATION, bearer(token)));
	}

	private static String logoUrl(ResultActions result) throws Exception {
		return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.logoUrl");
	}

	private static Path logoFile(String url) {
		return Path.of("target/test-images/logos").resolve(url.substring("/logos/".length()));
	}

	private ResultActions save(String token, String body) throws Exception {
		return mvc.perform(put("/admin/settings").header(HttpHeaders.AUTHORIZATION, bearer(token))
			.contentType(MediaType.APPLICATION_JSON)
			.content(body));
	}

	private ResultActions features(String token, String body) throws Exception {
		return mvc.perform(put("/admin/settings/features").header(HttpHeaders.AUTHORIZATION, bearer(token))
			.contentType(MediaType.APPLICATION_JSON)
			.content(body));
	}

	private ResultActions terms(String token, String waiter, String items, String send) throws Exception {
		return mvc.perform(put("/admin/settings/terms").header(HttpHeaders.AUTHORIZATION, bearer(token))
			.contentType(MediaType.APPLICATION_JSON)
			.content(json("waiter", waiter, "items", items, "send", send)));
	}

	private ResultActions template(String token, String template) throws Exception {
		return mvc.perform(post("/admin/settings/template").header(HttpHeaders.AUTHORIZATION, bearer(token))
			.contentType(MediaType.APPLICATION_JSON)
			.content(json("template", template)));
	}

	private static void await(CountDownLatch latch) {
		try {
			latch.await(10, TimeUnit.SECONDS);
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
		}
	}

}
