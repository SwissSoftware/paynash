package ch.paynash.pos.printing;

import java.util.Locale;

/**
 * An Epson printer reached over ePOS-Print. {@code address} is a host or IP, optionally with port, or a full
 * {@code http(s)://} base URL. {@code printsTickets} means it prints the lines of the categories assigned to it,
 * {@code printsReceipts} that it prints invoice receipts (change printer-category-routing, design D1).
 */
public record Printer(long id, String name, String address, String deviceId, boolean printsTickets,
		boolean printsReceipts, boolean active) {

	/**
	 * An address without scheme, trailing slash, and default port, in lower case, for comparing (change
	 * redirect-open-tickets, design D3).
	 */
	static String host(String address) {
		String a = address.trim().toLowerCase(Locale.ROOT).replaceFirst("^https?://", "");
		if (a.endsWith("/")) {
			a = a.substring(0, a.length() - 1);
		}
		return a.endsWith(":80") ? a.substring(0, a.length() - 3) : a;
	}

}
