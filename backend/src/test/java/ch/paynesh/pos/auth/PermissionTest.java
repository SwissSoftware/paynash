package ch.paynesh.pos.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import ch.paynesh.pos.settings.Template;
import ch.paynesh.pos.staff.Role;
import ch.paynesh.pos.support.IntegrationTest;

class PermissionTest extends IntegrationTest {

	@Test
	void unauthenticatedRequestIsRejectedWith401() throws Exception {
		mvc.perform(get("/auth/me")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.status").value(401));
		mvc.perform(get("/admin/staff")).andExpect(status().isUnauthorized());
	}

	@Test
	void invalidTokenIsRejectedWith401() throws Exception {
		mvc.perform(get("/auth/me").header(HttpHeaders.AUTHORIZATION, bearer("not-a-token")))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void waiterOnAdminRouteIsRejectedWith403() throws Exception {
		createStaff("anna", Role.WAITER, "4711");
		String token = login("anna", "4711");
		mvc.perform(get("/admin/staff").header(HttpHeaders.AUTHORIZATION, bearer(token)))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.status").value(403));
	}

	@Test
	void waiterCannotExport() throws Exception {
		createStaff("anna", Role.WAITER, "4711");
		String token = login("anna", "4711");
		mvc.perform(get("/exports/orders.csv").header(HttpHeaders.AUTHORIZATION, bearer(token)))
			.andExpect(status().isForbidden());
	}

	@Test
	void adminHasAdminAndWaiterPermissions() throws Exception {
		createStaff("boss", Role.ADMIN, "1111");
		String token = login("boss", "1111");
		mvc.perform(get("/admin/staff").header(HttpHeaders.AUTHORIZATION, bearer(token))).andExpect(status().isOk());
		mvc.perform(get("/auth/me").header(HttpHeaders.AUTHORIZATION, bearer(token))).andExpect(status().isOk());
	}

	@Test
	void stationReachesOnlyItsOwnSession() throws Exception {
		createStaff("station-bar", Role.STATION, "5555");
		String token = login("station-bar", "5555");
		for (String path : new String[] { "/orders", "/menu", "/tables", "/admin/staff", "/admin/printers",
				"/exports/orders.csv" }) {
			mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, bearer(token))).andExpect(status().isForbidden());
		}
		mvc.perform(post("/orders").header(HttpHeaders.AUTHORIZATION, bearer(token))
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"tableLabel\":\"1\",\"lines\":[]}")).andExpect(status().isForbidden());
		mvc.perform(get("/auth/me").header(HttpHeaders.AUTHORIZATION, bearer(token)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.role").value("station"));
		mvc.perform(post("/auth/logout").header(HttpHeaders.AUTHORIZATION, bearer(token)))
			.andExpect(status().isNoContent());
	}

	@Test
	void waiterAndAdminCannotUseStationRoutes() throws Exception {
		createStaff("anna", Role.WAITER, "4711");
		createStaff("boss", Role.ADMIN, "1111");
		for (String token : new String[] { login("anna", "4711"), login("boss", "1111") }) {
			mvc.perform(get("/station/printers").header(HttpHeaders.AUTHORIZATION, bearer(token)))
				.andExpect(status().isForbidden());
		}
	}

	@Test
	void healthAndLoginArePublic() throws Exception {
		mvc.perform(get("/health")).andExpect(status().isOk());
	}

	/** Spec business-features, "Functions follow the features"; spec staff-access, station scenarios (design D6). */
	@Test
	void switchedOffTablesAndStationsAreRejected() throws Exception {
		createStaff("boss", Role.ADMIN, "1111");
		createStaff("station-bar", Role.STATION, "5555");
		String stationToken = login("station-bar", "5555");
		String admin = login("boss", "1111");
		settingsService.applyTemplate(Template.SALON);

		for (String path : new String[] { "/tables", "/admin/tables", "/table-groups", "/admin/table-groups" }) {
			mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, bearer(admin)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("feature_disabled"));
		}
		// The logged-in station's session no longer counts, so it returns to the login screen.
		mvc.perform(get("/station/printers").header(HttpHeaders.AUTHORIZATION, bearer(stationToken)))
			.andExpect(status().isUnauthorized());
		mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
			.content(json("username", "station-bar", "pin", "5555")))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.detail").value("Station accounts cannot log in while stations are off"));

		settingsService.applyTemplate(Template.EVENT);
		mvc.perform(get("/station/printers").header(HttpHeaders.AUTHORIZATION, bearer(stationToken)))
			.andExpect(status().isOk());
		mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
			.content(json("username", "station-bar", "pin", "5555")))
			.andExpect(status().isOk());
	}

	@Test
	void eventModeKeepsTableAndStationFunctions() throws Exception {
		createStaff("boss", Role.ADMIN, "1111");
		createStaff("station-bar", Role.STATION, "5555");
		String admin = login("boss", "1111");
		mvc.perform(get("/tables").header(HttpHeaders.AUTHORIZATION, bearer(admin))).andExpect(status().isOk());
		mvc.perform(get("/admin/tables").header(HttpHeaders.AUTHORIZATION, bearer(admin))).andExpect(status().isOk());
		String station = login("station-bar", "5555");
		mvc.perform(get("/station/printers").header(HttpHeaders.AUTHORIZATION, bearer(station)))
			.andExpect(status().isOk());
	}

}
