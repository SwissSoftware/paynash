package ch.paynesh.pos.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import ch.paynesh.pos.support.IntegrationTest;
import io.swagger.parser.OpenAPIParser;

/** Validates the generated OpenAPI document and writes it to target/openapi.json. */
class OpenApiTest extends IntegrationTest {

	@Test
	void generatedSpecIsValidAndDocumentsTheApi() throws Exception {
		String spec = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn().getResponse()
			.getContentAsString();

		var result = new OpenAPIParser().readContents(spec, null, null);
		assertThat(result.getMessages()).isEmpty();
		var api = result.getOpenAPI();
		assertThat(api.getPaths()).containsKeys("/auth/login", "/auth/logout", "/auth/me", "/admin/staff",
				"/admin/staff/{id}", "/admin/staff/{id}/pin");
		assertThat(api.getPaths()).containsKeys("/orders", "/orders/{id}", "/admin/orders/{id}/lines/{lineId}/cancel",
				"/admin/orders/{id}/void");
		assertThat(api.getPaths()).containsKeys("/tables", "/admin/tables", "/admin/tables/{id}", "/admin/tables/delete", "/table-groups",
				"/admin/table-groups", "/admin/table-groups/{id}", "/admin/table-groups/order", "/admin/printers/discover");
		assertThat(api.getPaths()).containsKeys("/admin/printers", "/admin/printers/{id}", "/admin/printers/{id}/test",
				"/orders/{orderId}/tickets/{ticketId}/reprint");
		assertThat(api.getPaths().get("/admin/printers/{id}").getDelete()).isNotNull();
		assertThat(api.getPaths()).containsKey("/exports/orders.csv");
		assertThat(api.getPaths()).containsKeys("/settings", "/admin/settings", "/admin/settings/features", "/admin/settings/terms", "/admin/settings/template",
				"/admin/settings/logo", "/logos/{ref}");
		assertThat(api.getPaths().get("/admin/settings/logo").getPost()).isNotNull();
		assertThat(api.getPaths().get("/admin/settings/logo").getDelete()).isNotNull();
		assertThat(api.getPaths().get("/logos/{ref}").getGet().getSecurity()).isEmpty();
		assertThat(api.getPaths()).containsKeys("/customers", "/customers/{id}", "/customers/duplicates",
				"/admin/customers/{id}", "/admin/customers/{id}/deactivate", "/admin/customers/{id}/reactivate",
				"/admin/customers/{id}/export");
		assertThat(api.getPaths()).containsKeys("/orders/{orderId}/invoice", "/invoices", "/invoices/{id}",
				"/invoices/{id}/payment", "/invoices/{id}/receipt", "/invoices/{id}/pdf", "/admin/invoices/{id}/cancel",
				"/admin/invoices/{id}/payment/undo");
		assertThat(api.getPaths()).containsKeys("/admin/reports/sales", "/admin/reports/sales.xlsx");
		assertThat(api.getPaths()).containsKeys("/station/printers", "/station/tickets", "/station/tickets/{id}/resolve",
				"/station/tickets/{id}/reprint", "/station/orders/{id}", "/station/orders/{id}/lines/{lineId}/cancel",
				"/station/orders/{id}/void");
		assertThat(api.getPaths().get("/station/tickets/{id}/resolve").getPost().getParameters())
			.anySatisfy(p -> assertThat(p.getName()).isEqualTo(IdempotencyFilter.HEADER));
		assertThat(api.getPaths()).doesNotContainKeys("/orders/{id}/lines", "/orders/{id}/send");
		assertThat(api.getPaths().get("/orders").getPost().getParameters())
			.anySatisfy(p -> assertThat(p.getName()).isEqualTo(IdempotencyFilter.HEADER));
		assertThat(api.getPaths().get("/orders/{id}").getGet().getParameters())
			.noneSatisfy(p -> assertThat(p.getName()).isEqualTo(IdempotencyFilter.HEADER));
		assertThat(api.getComponents().getSecuritySchemes()).containsKey("bearer");
		assertThat(api.getPaths().get("/auth/login").getPost().getSecurity()).isEmpty();

		Files.writeString(Path.of("target/openapi.json"), spec);
	}

}
