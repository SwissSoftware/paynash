package ch.paynesh.pos.table;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class TableRepository {

	private static final String COLUMNS = "id, number, name, active, group_id";

	private final JdbcClient jdbc;

	public TableRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public List<DiningTable> findAll() {
		return jdbc.sql("SELECT " + COLUMNS + " FROM dining_table").query(this::map).list();
	}

	public Optional<DiningTable> findById(long id) {
		return jdbc.sql("SELECT " + COLUMNS + " FROM dining_table WHERE id = ?").param(id).query(this::map).optional();
	}

	/** Whether another table than {@code exceptId} already uses {@code number}, including inactive ones. */
	public boolean existsByNumber(String number, long exceptId) {
		return jdbc.sql("SELECT count(*) FROM dining_table WHERE upper(number) = upper(?) AND id <> ?")
			.params(number, exceptId)
			.query(Long.class)
			.single() > 0;
	}

	public long insert(String number, String name, boolean active, Long groupId) {
		return jdbc.sql("INSERT INTO dining_table (number, name, active, group_id) VALUES (?, ?, ?, ?) RETURNING id")
			.params(number, name, active, groupId)
			.query(Long.class)
			.single();
	}

	public void update(long id, String number, String name, boolean active, Long groupId) {
		jdbc.sql("UPDATE dining_table SET number = ?, name = ?, active = ?, group_id = ? WHERE id = ?")
			.params(number, name, active, groupId, id)
			.update();
	}

	public void delete(long id) {
		jdbc.sql("DELETE FROM dining_table WHERE id = ?").param(id).update();
	}

	public void deleteAll(List<Long> ids) {
		if (ids.isEmpty()) {
			return;
		}
		jdbc.sql("DELETE FROM dining_table WHERE id IN (:ids)").param("ids", ids).update();
	}

	// --- groups

	public List<TableGroup> findAllGroups() {
		return jdbc.sql("SELECT id, name, display_order FROM table_group ORDER BY display_order, lower(name)")
			.query(this::mapGroup)
			.list();
	}

	public Optional<TableGroup> findGroup(long id) {
		return jdbc.sql("SELECT id, name, display_order FROM table_group WHERE id = ?")
			.param(id)
			.query(this::mapGroup)
			.optional();
	}

	public boolean groupNameExists(String name, Long exceptId) {
		return jdbc.sql("SELECT count(*) FROM table_group WHERE lower(name) = lower(?) AND id <> coalesce(?, -1)")
			.params(name, exceptId)
			.query(Long.class)
			.single() > 0;
	}

	/** Appends the group after all others. */
	public long insertGroup(String name) {
		return jdbc.sql("""
				INSERT INTO table_group (name, display_order)
				VALUES (?, (SELECT coalesce(max(display_order), -1) + 1 FROM table_group)) RETURNING id""")
			.param(name)
			.query(Long.class)
			.single();
	}

	public void renameGroup(long id, String name) {
		jdbc.sql("UPDATE table_group SET name = ? WHERE id = ?").params(name, id).update();
	}

	public void setGroupOrder(long id, int order) {
		jdbc.sql("UPDATE table_group SET display_order = ? WHERE id = ?").params(order, id).update();
	}

	/** The group's tables keep existing without a group ({@code ON DELETE SET NULL}). */
	public void deleteGroup(long id) {
		jdbc.sql("DELETE FROM table_group WHERE id = ?").param(id).update();
	}

	private DiningTable map(ResultSet rs, int row) throws SQLException {
		Long groupId = rs.getObject("group_id", Long.class);
		return new DiningTable(rs.getLong("id"), rs.getString("number"), rs.getString("name"), rs.getBoolean("active"),
				groupId);
	}

	private TableGroup mapGroup(ResultSet rs, int row) throws SQLException {
		return new TableGroup(rs.getLong("id"), rs.getString("name"), rs.getInt("display_order"));
	}

}
