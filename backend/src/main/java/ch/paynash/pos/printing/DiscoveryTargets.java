package ch.paynash.pos.printing;

import java.util.List;
import java.util.stream.IntStream;

import org.springframework.stereotype.Component;

/**
 * The addresses the printer search probes for a network (add-printer-discovery, design D1). Tests replace it to point
 * the search at fake printers on localhost.
 */
@Component
public class DiscoveryTargets {

	/** {@code network} is the first three octets, e.g. "192.168.1"; the result is ".1" to ".254" in order. */
	public List<String> hosts(String network) {
		return IntStream.rangeClosed(1, 254).mapToObj(i -> network + "." + i).toList();
	}

}
