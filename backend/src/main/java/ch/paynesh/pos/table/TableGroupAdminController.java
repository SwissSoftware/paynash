package ch.paynesh.pos.table;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ch.paynesh.pos.settings.Feature;
import ch.paynesh.pos.settings.RequiresFeature;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** Table groups such as rows or areas (change add-table-groups, design D2). */
@RestController
@RequiresFeature(Feature.TABLES)
@RequestMapping("/admin/table-groups")
@Tag(name = "Admin: tables")
public class TableGroupAdminController {

	private final TableService service;

	public TableGroupAdminController(TableService service) {
		this.service = service;
	}

	public record AdminTableGroupView(long id, String name, int displayOrder) {

		static AdminTableGroupView of(TableGroup g) {
			return new AdminTableGroupView(g.id(), g.name(), g.displayOrder());
		}

	}

	/** {@code name} is trimmed and validated (1 to 60 characters, unique ignoring case) by the service. */
	public record TableGroupRequest(String name) {
	}

	public record TableGroupOrderRequest(@NotNull List<Long> ids) {
	}

	@GetMapping
	@Operation(summary = "All table groups in display order")
	public List<AdminTableGroupView> list() {
		return service.groups().stream().map(AdminTableGroupView::of).toList();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Create a table group (appended at the end)")
	public AdminTableGroupView create(@RequestBody TableGroupRequest r) {
		return AdminTableGroupView.of(service.createGroup(r.name()));
	}

	@PutMapping("/{id}")
	@Operation(summary = "Rename a table group")
	public AdminTableGroupView rename(@PathVariable long id, @RequestBody TableGroupRequest r) {
		return AdminTableGroupView.of(service.renameGroup(id, r.name()));
	}

	@PutMapping("/order")
	@Operation(summary = "Reorder table groups", description = "ids must list every group exactly once.")
	public List<AdminTableGroupView> reorder(@Valid @RequestBody TableGroupOrderRequest r) {
		return service.reorderGroups(r.ids()).stream().map(AdminTableGroupView::of).toList();
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Delete a table group", description = "Its tables are kept without a group.")
	public void delete(@PathVariable long id) {
		service.deleteGroup(id);
	}

}
