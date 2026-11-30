package ch.paynash.pos.table;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ch.paynash.pos.common.ApiException;
import ch.paynash.pos.common.TableLabels;

/**
 * The restaurant's tables and table groups (spec table-management). Orders keep their table label as text, so
 * changing or deleting a table or group never looks at orders (design D3).
 */
@Service
public class TableService {

	/** Purely numeric numbers first, in numeric order, then the rest alphabetically (design D5). */
	static final Comparator<DiningTable> BY_NUMBER = Comparator
		.comparing((DiningTable t) -> !isNumeric(t.number()))
		.thenComparing(t -> isNumeric(t.number()) ? Long.parseLong(t.number()) : 0L)
		.thenComparing(DiningTable::number);

	private final TableRepository tables;

	public TableService(TableRepository tables) {
		this.tables = tables;
	}

	public List<DiningTable> all() {
		return tables.findAll().stream().sorted(BY_NUMBER).toList();
	}

	public List<DiningTable> active() {
		return tables.findAll().stream().filter(DiningTable::active).sorted(BY_NUMBER).toList();
	}

	@Transactional
	public DiningTable create(String number, String name, boolean active, Long groupId) {
		String n = normalize(number, -1);
		requireGroup(groupId);
		try {
			return get(tables.insert(n, blankToNull(name), active, groupId));
		}
		catch (DuplicateKeyException ex) {
			throw numberTaken();
		}
	}

	@Transactional
	public DiningTable update(long id, String number, String name, boolean active, Long groupId) {
		get(id);
		String n = normalize(number, id);
		requireGroup(groupId);
		try {
			tables.update(id, n, blankToNull(name), active, groupId);
		}
		catch (DuplicateKeyException ex) {
			throw numberTaken();
		}
		return get(id);
	}

	@Transactional
	public void delete(long id) {
		get(id);
		tables.delete(id);
	}

	/** Deletes all given tables in one transaction; ids that do not exist are skipped (design D8). */
	@Transactional
	public void deleteMany(List<Long> ids) {
		if (ids == null || ids.isEmpty()) {
			throw ApiException.validation("ids", "Choose at least one table");
		}
		tables.deleteAll(ids.stream().filter(Objects::nonNull).distinct().toList());
	}

	// --- groups (design D2)

	public List<TableGroup> groups() {
		return tables.findAllGroups();
	}

	@Transactional
	public TableGroup createGroup(String name) {
		String trimmed = groupName(name, null);
		try {
			return group(tables.insertGroup(trimmed));
		}
		catch (DuplicateKeyException ex) {
			throw groupNameTaken();
		}
	}

	@Transactional
	public TableGroup renameGroup(long id, String name) {
		group(id);
		String trimmed = groupName(name, id);
		try {
			tables.renameGroup(id, trimmed);
		}
		catch (DuplicateKeyException ex) {
			throw groupNameTaken();
		}
		return group(id);
	}

	/** {@code ids} must list every group exactly once, in the new order. */
	@Transactional
	public List<TableGroup> reorderGroups(List<Long> ids) {
		Set<Long> existing = new HashSet<>(tables.findAllGroups().stream().map(TableGroup::id).toList());
		if (ids.size() != existing.size() || !existing.equals(new HashSet<>(ids))) {
			throw ApiException.validation("ids", "Must list every entry exactly once");
		}
		for (int i = 0; i < ids.size(); i++) {
			tables.setGroupOrder(ids.get(i), i);
		}
		return tables.findAllGroups();
	}

	/** Its tables stay, without a group. */
	@Transactional
	public void deleteGroup(long id) {
		group(id);
		tables.deleteGroup(id);
	}

	private String groupName(String name, Long exceptId) {
		String trimmed = name == null ? "" : name.trim();
		if (trimmed.isEmpty() || trimmed.length() > 60) {
			throw ApiException.validation("name", "Name must be 1 to 60 characters");
		}
		if (tables.groupNameExists(trimmed, exceptId)) {
			throw groupNameTaken();
		}
		return trimmed;
	}

	private void requireGroup(Long groupId) {
		if (groupId != null && tables.findGroup(groupId).isEmpty()) {
			throw ApiException.validation("groupId", "This group does not exist");
		}
	}

	private TableGroup group(long id) {
		return tables.findGroup(id).orElseThrow(() -> ApiException.notFound("Table group"));
	}

	private String normalize(String number, long id) {
		String n = TableLabels.normalize(number, "number", "Number");
		if (tables.existsByNumber(n, id)) {
			throw numberTaken();
		}
		return n;
	}

	private DiningTable get(long id) {
		return tables.findById(id).orElseThrow(() -> ApiException.notFound("Table"));
	}

	private static boolean isNumeric(String number) {
		return number.chars().allMatch(Character::isDigit);
	}

	private static ApiException numberTaken() {
		return ApiException.validation("number", "This number is already in use");
	}

	private static ApiException groupNameTaken() {
		return ApiException.validation("name", "A group with this name already exists");
	}

	private static String blankToNull(String s) {
		return s == null || s.isBlank() ? null : s.trim();
	}

}
