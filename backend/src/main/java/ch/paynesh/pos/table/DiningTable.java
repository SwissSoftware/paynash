package ch.paynesh.pos.table;

/**
 * A table of the restaurant. {@code number} is upper-case and is what orders store as their table label.
 * {@code groupId} is null for ungrouped tables.
 */
public record DiningTable(long id, String number, String name, boolean active, Long groupId) {
}
