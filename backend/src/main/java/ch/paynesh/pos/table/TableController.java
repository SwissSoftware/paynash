package ch.paynesh.pos.table;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import ch.paynesh.pos.settings.Feature;
import ch.paynesh.pos.settings.RequiresFeature;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/** The tables a waiter can pick when taking an order. */
@RestController
@RequiresFeature(Feature.TABLES)
@Tag(name = "Tables")
public class TableController {

	private final TableService service;

	public TableController(TableService service) {
		this.service = service;
	}

	/** {@code groupId} is null for ungrouped tables. */
	public record TableView(long id, String number, String name, Long groupId) {
	}

	public record TableGroupView(long id, String name) {
	}

	@GetMapping("/tables")
	@Operation(summary = "Active tables, sorted by number (\"2\" before \"10\")")
	public List<TableView> list() {
		return service.active().stream().map(t -> new TableView(t.id(), t.number(), t.name(), t.groupId())).toList();
	}

	/** The app shows a tab for each group that has active tables (change add-table-groups, design D3). */
	@GetMapping("/table-groups")
	@Operation(summary = "Table groups in the order set by the admin")
	public List<TableGroupView> groups() {
		return service.groups().stream().map(g -> new TableGroupView(g.id(), g.name())).toList();
	}

}
