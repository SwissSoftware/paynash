package ch.paynesh.pos.support;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import ch.paynesh.pos.printing.DiscoveryTargets;

/**
 * Points the printer search at fake printers on localhost: each network maps to the addresses set by the test, and
 * every network searched is recorded. Unknown networks have no addresses, so tests never probe the real LAN.
 */
public class FakeDiscoveryTargets extends DiscoveryTargets {

	private final Map<String, List<String>> hosts = new ConcurrentHashMap<>();

	public final List<String> searched = new java.util.concurrent.CopyOnWriteArrayList<>();

	public void set(String network, List<String> addresses) {
		hosts.put(network, addresses);
	}

	@Override
	public List<String> hosts(String network) {
		searched.add(network);
		return hosts.getOrDefault(network, List.of());
	}

	public void reset() {
		hosts.clear();
		searched.clear();
	}

}
