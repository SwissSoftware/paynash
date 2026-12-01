package ch.paynash.pos.printing;

import java.util.ArrayList;
import java.util.List;

/**
 * A rendered ticket: rows of text, each printed large (double width and height) or normal. Stored in
 * {@code print_job.content} as one row per line, large rows prefixed with "# " and normal rows with two spaces, so a
 * reprint prints exactly the same and the stored text is readable.
 */
public record Ticket(List<Row> rows) {

	public record Row(boolean large, String text) {
	}

	public static Ticket decode(String content) {
		List<Row> rows = new ArrayList<>();
		for (String line : content.split("\n", -1)) {
			rows.add(new Row(line.startsWith("# "), line.length() >= 2 ? line.substring(2) : ""));
		}
		return new Ticket(rows);
	}

	public String encode() {
		var sb = new StringBuilder();
		for (Row row : rows) {
			if (!sb.isEmpty()) {
				sb.append('\n');
			}
			sb.append(row.large() ? "# " : "  ").append(row.text());
		}
		return sb.toString();
	}

	/** The same ticket with a REPRINT banner on top, so it is not mistaken for a new order. */
	public Ticket asReprint() {
		List<Row> marked = new ArrayList<>();
		marked.add(new Row(true, "*** REPRINT ***"));
		marked.addAll(rows);
		return new Ticket(marked);
	}

	/** The ticket with its running number on top, e.g. "BAR 0142" (design D3). */
	public Ticket numbered(String printerName, int ticketNo) {
		List<Row> numbered = new ArrayList<>();
		numbered.add(new Row(true, label(printerName, ticketNo)));
		numbered.addAll(rows);
		return new Ticket(numbered);
	}

	/** The ticket with its number row replaced, for a ticket moved to another printer (redirect-open-tickets, D4). */
	public Ticket relabeled(String printerName, int ticketNo) {
		List<Row> relabeled = new ArrayList<>(rows);
		relabeled.set(0, new Row(true, label(printerName, ticketNo)));
		return new Ticket(relabeled);
	}

	public static String label(String printerName, int ticketNo) {
		return printerName.toUpperCase() + " " + String.format("%04d", ticketNo);
	}

	public static Builder builder() {
		return new Builder();
	}

	public static final class Builder {

		private final List<Row> rows = new ArrayList<>();

		public Builder large(String text) {
			rows.add(new Row(true, text));
			return this;
		}

		public Builder normal(String text) {
			rows.add(new Row(false, text));
			return this;
		}

		public Builder separator() {
			return normal("-".repeat(TicketRenderer.WIDTH));
		}

		public Ticket build() {
			return new Ticket(List.copyOf(rows));
		}

	}

}
