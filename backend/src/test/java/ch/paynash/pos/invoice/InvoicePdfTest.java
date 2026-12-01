package ch.paynash.pos.invoice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.openpdf.text.PageSize;
import org.openpdf.text.Utilities;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.springframework.http.HttpHeaders;

import ch.paynash.pos.settings.SettingsService;
import ch.paynash.pos.support.TestImages;

class InvoicePdfTest extends InvoiceTestSupport {

	@Test
	void pdfIsA4AndContainsTheInvoice() throws Exception {
		settingsService.updateDetails(new SettingsService.DetailsInput("Kosmetik Aurora", "Bahnhofstrasse 1", "8001",
				"Zürich", "044 123 45 67", null, null, "CH93 0076 2011 6238 5295 7", "Aurora GmbH", true,
				"CHE-116.281.710 MWST", null, null));
		long zoe = customer("Zoë", "Müller", "Seestrasse 7", "8002", "Zürich");
		long invoice = issued(confirm(zoe, json("menuItemId", facial, "qty", 1, "note", "empfindliche Haut"),
				line(tint, 2)));

		byte[] pdf = download(invoice, "Rechnung-2026-0001.pdf");
		var reader = new PdfReader(pdf);
		assertThat(reader.getPageSize(1).getWidth()).isEqualTo(PageSize.A4.getWidth());
		assertThat(reader.getPageSize(1).getHeight()).isEqualTo(PageSize.A4.getHeight());
		String text = new PdfTextExtractor(reader).getTextFromPage(1);
		assertThat(text).contains("Rechnung 2026-0001", "Kosmetik Aurora", "Zürich", "Zoë Müller", "Seestrasse 7",
				"Facial", "empfindliche Haut", "Eyebrow tint", "120.00", "50.00", "170.00", "Total CHF",
				"MWST-Nr. CHE-116.281.710 MWST", "8.1%", "12.74", "IBAN CH93 0076 2011 6238 5295 7")
			.doesNotContain("STORNIERT");
	}

	/** Change invoices-without-customer, design D3: no recipient and no customer number. */
	@Test
	void pdfWithoutCustomerHasNoRecipient() throws Exception {
		settingsService.applyTemplate(ch.paynash.pos.settings.Template.COUNTER);
		settingsService.updateFeatures(java.util.EnumSet.of(ch.paynash.pos.settings.Feature.INVOICES));
		long order = id(postJson(staff, "/orders", "{\"lines\":[" + line(tint, 2) + "]}")
			.andExpect(status().isCreated()));
		long invoice = issued(order);
		String text = new PdfTextExtractor(new PdfReader(download(invoice, "Rechnung-2026-0001.pdf")))
			.getTextFromPage(1);
		assertThat(text).contains("Rechnung 2026-0001", "Kosmetik Aurora", "Eyebrow tint", "50.00", "Total CHF")
			.doesNotContain("Kunde Nr.", "Laura Meier");
	}

	@Test
	void cancelledInvoiceIsMarkedStorniert() throws Exception {
		long invoice = issued(confirm(laura, line(facial, 1)));
		postJson(boss, "/admin/invoices/" + invoice + "/cancel", json("reason", "falsche Leistung"))
			.andExpect(status().isOk());
		String text = new PdfTextExtractor(new PdfReader(download(invoice, "Rechnung-2026-0001.pdf")))
			.getTextFromPage(1);
		assertThat(text).contains("STORNIERT", "falsche Leistung");
	}

	@Test
	void laterDownloadHasTheSameTextAfterTheBusinessMoved() throws Exception {
		long invoice = issued(confirm(laura, line(facial, 1)));
		String first = new PdfTextExtractor(new PdfReader(download(invoice, "Rechnung-2026-0001.pdf")))
			.getTextFromPage(1);

		settingsService.updateDetails(new SettingsService.DetailsInput("Kosmetik Aurora", "Marktgasse 9", "3011",
				"Bern", null, null, null, null, null, false, null, null, null));
		String second = new PdfTextExtractor(new PdfReader(download(invoice, "Rechnung-2026-0001.pdf")))
			.getTextFromPage(1);

		assertThat(second).isEqualTo(first).contains("Bahnhofstrasse 1").doesNotContain("Marktgasse");
	}

	// --- logo (change add-business-logo, design D5)

	@Test
	void pdfWithLogoEmbedsOneImageAboveTheSenderBlock() throws Exception {
		settingsService.replaceLogo(TestImages.png(600, 300));
		byte[] pdf = download(issued(confirm(laura, line(facial, 1))), "Rechnung-2026-0001.pdf");

		var images = PdfImages.images(pdf);
		assertThat(images).hasSize(1);
		assertWithinLogoBox(images.get(0));
		assertThat(new PdfTextExtractor(new PdfReader(pdf)).getTextFromPage(1)).contains("Kosmetik Aurora",
				"Bahnhofstrasse 1", "Laura Meier");
	}

	@Test
	void pdfWithoutLogoHasNoImage() throws Exception {
		byte[] pdf = download(issued(confirm(laura, line(facial, 1))), "Rechnung-2026-0001.pdf");
		assertThat(PdfImages.images(pdf)).isEmpty();
	}

	@Test
	void veryWideLogoIsScaledToTheBoxWidthKeepingItsAspectRatio() throws Exception {
		settingsService.replaceLogo(TestImages.png(2000, 200));
		var image = PdfImages.images(download(issued(confirm(laura, line(facial, 1))), "Rechnung-2026-0001.pdf"))
			.get(0);
		assertWithinLogoBox(image);
		// The logo is stored at 1200 x 120 px; scaled to 60 mm wide it is 6 mm high.
		assertThat(image.width()).isCloseTo(mm(60), org.assertj.core.data.Offset.offset(0.1f));
		assertThat(image.height()).isCloseTo(mm(6), org.assertj.core.data.Offset.offset(0.1f));
	}

	@Test
	void missingLogoFileRendersWithoutLogo() throws Exception {
		jdbc.sql("UPDATE installation_settings SET logo_ref = '0123456789abcdef0123456789abcdef.png'").update();
		byte[] pdf = download(issued(confirm(laura, line(facial, 1))), "Rechnung-2026-0001.pdf");
		assertThat(PdfImages.images(pdf)).isEmpty();
		assertThat(new PdfTextExtractor(new PdfReader(pdf)).getTextFromPage(1)).contains("Kosmetik Aurora");
	}

	// --- logo snapshot (3.3)

	@Test
	void issuedInvoiceKeepsItsLogoAfterReplaceAndRemove() throws Exception {
		settingsService.replaceLogo(TestImages.png(400, 200));
		long first = issued(confirm(laura, line(facial, 1)));
		String logoA = PdfImages.images(download(first, "Rechnung-2026-0001.pdf")).get(0).hash();

		settingsService.replaceLogo(TestImages.png(400, 200));
		long second = issued(confirm(laura, line(facial, 1)));
		String logoB = PdfImages.images(download(second, "Rechnung-2026-0002.pdf")).get(0).hash();
		assertThat(logoB).isNotEqualTo(logoA);
		assertThat(PdfImages.images(download(first, "Rechnung-2026-0001.pdf")).get(0).hash()).isEqualTo(logoA);

		settingsService.removeLogo();
		assertThat(PdfImages.images(download(first, "Rechnung-2026-0001.pdf")).get(0).hash()).isEqualTo(logoA);
		long third = issued(confirm(laura, line(facial, 1)));
		assertThat(PdfImages.images(download(third, "Rechnung-2026-0003.pdf"))).isEmpty();
	}

	/** Inside the 60 x 20 mm box at 20 mm from the left and top, so clear of the address window (118 mm). */
	private static void assertWithinLogoBox(PdfImages.Placed image) {
		float top = PageSize.A4.getHeight() - mm(20);
		float tolerance = 0.1f;
		assertThat(image.x()).isCloseTo(mm(20), org.assertj.core.data.Offset.offset(tolerance));
		assertThat(image.y() + image.height()).isCloseTo(top, org.assertj.core.data.Offset.offset(tolerance));
		assertThat(image.width()).isLessThanOrEqualTo(mm(60) + tolerance);
		assertThat(image.height()).isLessThanOrEqualTo(mm(20) + tolerance);
		assertThat(image.x() + image.width()).isLessThan(mm(118));
	}

	private static float mm(float mm) {
		return Utilities.millimetersToPoints(mm);
	}

	private byte[] download(long invoice, String fileName) throws Exception {
		return as(staff, get("/invoices/" + invoice + "/pdf")).andExpect(status().isOk())
			.andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/pdf"))
			.andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\""))
			.andReturn()
			.getResponse()
			.getContentAsByteArray();
	}

}
