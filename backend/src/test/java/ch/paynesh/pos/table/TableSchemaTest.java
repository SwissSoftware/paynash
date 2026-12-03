package ch.paynesh.pos.table;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

import ch.paynesh.pos.support.IntegrationTest;

class TableSchemaTest extends IntegrationTest {

	@Test
	void numberIsUniqueIgnoringCase() {
		jdbc.sql("INSERT INTO dining_table (number) VALUES ('T5')").update();
		assertThatThrownBy(() -> jdbc.sql("INSERT INTO dining_table (number, active) VALUES ('t5', false)").update())
			.isInstanceOf(DuplicateKeyException.class);
	}

	@Test
	void groupNameIsUniqueIgnoringCase() {
		jdbc.sql("INSERT INTO table_group (name) VALUES ('Terrace')").update();
		assertThatThrownBy(() -> jdbc.sql("INSERT INTO table_group (name) VALUES ('terrace')").update())
			.isInstanceOf(DuplicateKeyException.class);
	}

	@Test
	void deletingAGroupKeepsItsTablesUngrouped() {
		long group = jdbc.sql("INSERT INTO table_group (name) VALUES ('Row 1') RETURNING id").query(Long.class).single();
		jdbc.sql("INSERT INTO dining_table (number, group_id) VALUES ('1', ?), ('2', ?)").params(group, group).update();
		jdbc.sql("DELETE FROM table_group WHERE id = ?").param(group).update();
		assertThat(jdbc.sql("SELECT count(*) FROM dining_table WHERE group_id IS NULL").query(Long.class).single())
			.isEqualTo(2);
	}

}
