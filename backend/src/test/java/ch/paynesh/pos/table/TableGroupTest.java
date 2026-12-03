package ch.paynesh.pos.table;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import ch.paynesh.pos.settings.Template;
import ch.paynesh.pos.support.IntegrationTest;

/** Spec table-management, "Admin manages table groups" and "Assign tables to a group" (change add-table-groups). */
class TableGroupTest extends IntegrationTest {

	private String admin;

	@BeforeEach
	void loginAsAdmin() throws Exception {
		admin = adminToken();
	}

	// --- groups (task 1.2)

	@Test
	void createdGroupsAreAppendedLast() throws Exception {
		createGroup("Row 1").andExpect(status().isCreated())
			.andExpect(jsonPath("$.name").value("Row 1"))
			.andExpect(jsonPath("$.displayOrder").value(0));
		createGroup("  Terrace ").andExpect(status().isCreated())
			.andExpect(jsonPath("$.name").value("Terrace"))
			.andExpect(jsonPath("$.displayOrder").value(1));
		as(admin, get("/admin/table-groups")).andExpect(jsonPath("$[*].name", contains("Row 1", "Terrace")));
	}

	@Test
	void duplicateNamesAreRejectedIgnoringCase() throws Exception {
		createGroup("Terrace");
		createGroup("terrace").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.name").value("A group with this name already exists"));
		long row = id(createGroup("Row 1"));
		renameGroup(row, "TERRACE").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.name").value("A group with this name already exists"));
		renameGroup(row, "row 1").andExpect(status().isOk()).andExpect(jsonPath("$.name").value("row 1"));
		assertThat(groupCount()).isEqualTo(2);
	}

	@Test
	void emptyAndTooLongNamesAreRejected() throws Exception {
		for (String name : new String[] { "", "   ", "x".repeat(61) }) {
			createGroup(name).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.name").exists());
		}
		as(admin, post("/admin/table-groups").contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.name").exists());
		createGroup("x".repeat(60)).andExpect(status().isCreated());
		long id = id(createGroup("Row 1"));
		renameGroup(id, "").andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.name").exists());
		renameGroup(id, "y".repeat(61)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.name").exists());
		assertThat(groupCount()).isEqualTo(2);
	}

	@Test
	void renameKeepsTablesAndShowsInWaiterList() throws Exception {
		long row = id(createGroup("Row 1"));
		createTable("12", row);
		renameGroup(row, "Window row").andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Window row"));
		as(admin, get("/admin/table-groups")).andExpect(jsonPath("$[*].name", contains("Window row")));
		as(admin, get("/table-groups")).andExpect(jsonPath("$[*].name", contains("Window row")));
		as(admin, get("/tables")).andExpect(jsonPath("$[0].groupId").value(row));
	}

	@Test
	void reorderChangesAdminAndWaiterOrder() throws Exception {
		long row1 = id(createGroup("Row 1"));
		long row2 = id(createGroup("Row 2"));
		long terrace = id(createGroup("Terrace"));
		reorder(terrace, row1, row2).andExpect(status().isOk())
			.andExpect(jsonPath("$[*].name", contains("Terrace", "Row 1", "Row 2")));
		as(admin, get("/admin/table-groups")).andExpect(jsonPath("$[*].name", contains("Terrace", "Row 1", "Row 2")));
		as(admin, get("/table-groups")).andExpect(jsonPath("$[*].name", contains("Terrace", "Row 1", "Row 2")));
		reorder(terrace, row1).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.ids").exists());
		reorder(terrace, row1, row1).andExpect(status().isBadRequest());
	}

	@Test
	void deleteKeepsTablesUngrouped() throws Exception {
		long terrace = id(createGroup("Terrace"));
		createTable("T1", terrace);
		createTable("T2", terrace);
		as(admin, delete("/admin/table-groups/" + terrace)).andExpect(status().isNoContent());
		as(admin, get("/admin/table-groups")).andExpect(jsonPath("$.length()").value(0));
		as(admin, get("/admin/tables")).andExpect(jsonPath("$[*].number", contains("T1", "T2")))
			.andExpect(jsonPath("$[0].groupId").isEmpty())
			.andExpect(jsonPath("$[1].groupId").isEmpty());
	}

	@Test
	void unknownGroupIsNotFound() throws Exception {
		renameGroup(999, "Row 1").andExpect(status().isNotFound());
		as(admin, delete("/admin/table-groups/999")).andExpect(status().isNotFound());
	}

	// --- tables in groups (task 1.3)

	@Test
	void createMoveAndClearTheGroupOfATable() throws Exception {
		long row1 = id(createGroup("Row 1"));
		long row2 = id(createGroup("Row 2"));
		long table = id(createTable("12", row1).andExpect(status().isCreated())
			.andExpect(jsonPath("$.groupId").value(row1)));
		updateTable(table, row2).andExpect(status().isOk()).andExpect(jsonPath("$.groupId").value(row2));
		as(admin, get("/admin/tables")).andExpect(jsonPath("$[0].groupId").value(row2));
		updateTable(table, null).andExpect(status().isOk()).andExpect(jsonPath("$.groupId").isEmpty());
		assertThat(jdbc.sql("SELECT group_id FROM dining_table WHERE id = ?").param(table).query(Long.class).optional())
			.isEmpty();
	}

	@Test
	void unknownGroupOfATableIsRejected() throws Exception {
		long row1 = id(createGroup("Row 1"));
		createTable("12", 999L).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.groupId").value("This group does not exist"));
		assertThat(jdbc.sql("SELECT count(*) FROM dining_table").query(Long.class).single()).isZero();
		long table = id(createTable("12", row1));
		updateTable(table, 999L).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.groupId").exists());
		as(admin, get("/admin/tables")).andExpect(jsonPath("$[0].groupId").value(row1));
	}

	// --- waiter data (task 1.4)

	@Test
	void waiterGetsGroupsInAdminOrderAndTablesWithTheirGroup() throws Exception {
		long terrace = id(createGroup("Terrace"));
		long row1 = id(createGroup("Row 1"));
		reorder(row1, terrace);
		createTable("2", row1);
		createTable("T1", null);
		createTable("10", terrace);
		String waiter = waiterToken();
		as(waiter, get("/table-groups")).andExpect(status().isOk())
			.andExpect(jsonPath("$[*].name", contains("Row 1", "Terrace")))
			.andExpect(jsonPath("$[0].id").value(row1))
			.andExpect(jsonPath("$[0].displayOrder").doesNotExist());
		as(waiter, get("/tables")).andExpect(status().isOk())
			.andExpect(jsonPath("$[*].number", contains("2", "10", "T1")))
			.andExpect(jsonPath("$[0].groupId").value(row1))
			.andExpect(jsonPath("$[1].groupId").value(terrace))
			.andExpect(jsonPath("$[2].groupId").isEmpty());
	}

	@Test
	void waiterCannotChangeGroups() throws Exception {
		long id = id(createGroup("Row 1"));
		String waiter = waiterToken();
		as(waiter, get("/admin/table-groups")).andExpect(status().isForbidden());
		as(waiter, post("/admin/table-groups").contentType(MediaType.APPLICATION_JSON).content(json("name", "Row 2")))
			.andExpect(status().isForbidden());
		as(waiter, put("/admin/table-groups/" + id).contentType(MediaType.APPLICATION_JSON)
			.content(json("name", "Row 9"))).andExpect(status().isForbidden());
		as(waiter, put("/admin/table-groups/order").contentType(MediaType.APPLICATION_JSON)
			.content("{\"ids\":[" + id + "]}")).andExpect(status().isForbidden());
		as(waiter, delete("/admin/table-groups/" + id)).andExpect(status().isForbidden());
		assertThat(jdbc.sql("SELECT name FROM table_group").query(String.class).list()).containsExactly("Row 1");
	}

	@Test
	void groupsNeedASession() throws Exception {
		mvc.perform(get("/table-groups")).andExpect(status().isUnauthorized());
		mvc.perform(get("/admin/table-groups")).andExpect(status().isUnauthorized());
	}

	@Test
	void groupsAreBlockedWhileTablesAreOff() throws Exception {
		settingsService.applyTemplate(Template.SALON);
		for (String path : new String[] { "/table-groups", "/admin/table-groups" }) {
			as(admin, get(path)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("feature_disabled"));
		}
		createGroup("Row 1").andExpect(status().isConflict());
		assertThat(groupCount()).isZero();
	}

	// --- helpers

	private ResultActions as(String token, MockHttpServletRequestBuilder request) throws Exception {
		return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, bearer(token)));
	}

	private ResultActions createGroup(String name) throws Exception {
		return as(admin, post("/admin/table-groups").contentType(MediaType.APPLICATION_JSON).content(json("name", name)));
	}

	private ResultActions renameGroup(long id, String name) throws Exception {
		return as(admin,
				put("/admin/table-groups/" + id).contentType(MediaType.APPLICATION_JSON).content(json("name", name)));
	}

	private ResultActions reorder(long... ids) throws Exception {
		StringBuilder list = new StringBuilder();
		for (long id : ids) {
			list.append(list.isEmpty() ? "" : ",").append(id);
		}
		return as(admin, put("/admin/table-groups/order").contentType(MediaType.APPLICATION_JSON)
			.content("{\"ids\":[" + list + "]}"));
	}

	private ResultActions createTable(String number, Long groupId) throws Exception {
		return as(admin, post("/admin/tables").contentType(MediaType.APPLICATION_JSON)
			.content("{\"number\":\"" + number + "\",\"groupId\":" + groupId + "}"));
	}

	private ResultActions updateTable(long id, Long groupId) throws Exception {
		String number = jdbc.sql("SELECT number FROM dining_table WHERE id = ?").param(id).query(String.class).single();
		return as(admin, put("/admin/tables/" + id).contentType(MediaType.APPLICATION_JSON)
			.content("{\"number\":\"" + number + "\",\"active\":true,\"groupId\":" + groupId + "}"));
	}

	private static long id(ResultActions created) throws Exception {
		return ((Number) JsonPath.read(created.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
	}

	private long groupCount() {
		return jdbc.sql("SELECT count(*) FROM table_group").query(Long.class).single();
	}

}
