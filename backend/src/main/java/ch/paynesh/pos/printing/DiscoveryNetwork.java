package ch.paynesh.pos.printing;

import java.util.regex.Pattern;

import ch.paynesh.pos.common.ApiException;

/**
 * Which /24 network the printer search covers (add-printer-discovery, design D3): the one the admin entered, else the
 * one of the admin's device. Only private networks are searched, so the server never probes addresses outside the
 * restaurant.
 */
final class DiscoveryNetwork {

	private static final Pattern NETWORK = Pattern.compile("(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})");

	private static final Pattern ADDRESS = Pattern.compile("(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})");

	static final String FIELD = "network";

	private DiscoveryNetwork() {
	}

	/**
	 * The network as its first three octets, e.g. "192.168.1".
	 * @param given what the admin entered, or null/blank
	 * @param forwardedFor the {@code X-Forwarded-For} header set by the reverse proxy, or null
	 * @param remoteAddress the address of the connection
	 */
	static String resolve(String given, String forwardedFor, String remoteAddress) {
		if (given != null && !given.isBlank()) {
			var m = NETWORK.matcher(given.trim());
			if (!m.matches() || !isPrivate(octets(m, 3))) {
				throw ApiException.validation(FIELD,
						"Enter a private network as its first three numbers, e.g. 192.168.1");
			}
			return given.trim();
		}
		String client = remoteAddress;
		if (forwardedFor != null && !forwardedFor.isBlank()) {
			String[] hops = forwardedFor.split(",");
			client = hops[hops.length - 1].trim();
		}
		var m = client == null ? null : ADDRESS.matcher(client);
		if (m == null || !m.matches()) {
			throw unknown();
		}
		int[] o = octets(m, 4);
		if (o[3] > 255 || !isPrivate(o)) {
			throw unknown();
		}
		return o[0] + "." + o[1] + "." + o[2];
	}

	private static ApiException unknown() {
		return ApiException.validation(FIELD, "Enter the network to search, e.g. 192.168.1");
	}

	private static int[] octets(java.util.regex.Matcher m, int count) {
		int[] o = new int[count];
		for (int i = 0; i < count; i++) {
			o[i] = Integer.parseInt(m.group(i + 1));
		}
		return o;
	}

	/** 10.0.0.0/8, 172.16.0.0/12, or 192.168.0.0/16, with every octet 0 to 255. */
	private static boolean isPrivate(int[] o) {
		for (int x : o) {
			if (x > 255) {
				return false;
			}
		}
		return o[0] == 10 || (o[0] == 172 && o[1] >= 16 && o[1] <= 31) || (o[0] == 192 && o[1] == 168);
	}

}
