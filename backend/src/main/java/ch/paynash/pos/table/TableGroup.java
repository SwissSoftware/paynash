package ch.paynash.pos.table;

/** A group of tables, such as a row or an area of the restaurant (change add-table-groups). */
public record TableGroup(long id, String name, int displayOrder) {
}
