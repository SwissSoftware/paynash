package ch.paynesh.pos.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Failed logins per network address (spec staff-access, "Brute-force protection"; change cloud-hosting, design D7):
 * after {@link #MAX_FAILURES} failures within {@link #WINDOW}, every login from that address is rejected for
 * {@link #BLOCK}. Successful logins do not count. Kept in memory: each installation has its own backend, and losing
 * the counters on a restart is acceptable.
 */
@Component
public class LoginAddressLimit {

	static final int MAX_FAILURES = 20;

	static final Duration WINDOW = Duration.ofMinutes(15);

	static final Duration BLOCK = Duration.ofMinutes(15);

	/** Above this many tracked addresses, entries without recent failures are dropped. */
	private static final int PRUNE_ABOVE = 10_000;

	private static final Logger log = LoggerFactory.getLogger(LoginAddressLimit.class);

	private final Map<String, Deque<Instant>> failures = new HashMap<>();

	private final Map<String, Instant> blockedUntil = new HashMap<>();

	/** Whether logins from {@code address} are currently rejected. */
	public synchronized boolean blocked(String address, Instant now) {
		Instant until = blockedUntil.get(key(address));
		if (until == null) {
			return false;
		}
		if (now.isBefore(until)) {
			return true;
		}
		blockedUntil.remove(key(address));
		failures.remove(key(address));
		return false;
	}

	/** Counts a failed login from {@code address} and starts the block when the limit is reached. */
	public synchronized void failed(String address, Instant now) {
		String key = key(address);
		Deque<Instant> recent = failures.computeIfAbsent(key, k -> new ArrayDeque<>());
		dropOlderThanWindow(recent, now);
		recent.addLast(now);
		if (recent.size() >= MAX_FAILURES && !blockedUntil.containsKey(key)) {
			blockedUntil.put(key, now.plus(BLOCK));
			log.warn("Logins from {} rejected for {} after {} failed attempts within {}", key, BLOCK, MAX_FAILURES,
					WINDOW);
		}
		if (failures.size() > PRUNE_ABOVE) {
			prune(now);
		}
	}

	/** Forgets everything; for tests. */
	public synchronized void reset() {
		failures.clear();
		blockedUntil.clear();
	}

	private void prune(Instant now) {
		for (Iterator<Map.Entry<String, Deque<Instant>>> it = failures.entrySet().iterator(); it.hasNext();) {
			Map.Entry<String, Deque<Instant>> entry = it.next();
			dropOlderThanWindow(entry.getValue(), now);
			if (entry.getValue().isEmpty() && !blockedUntil.containsKey(entry.getKey())) {
				it.remove();
			}
		}
		blockedUntil.values().removeIf(until -> !now.isBefore(until));
	}

	private static void dropOlderThanWindow(Deque<Instant> recent, Instant now) {
		Instant from = now.minus(WINDOW);
		while (!recent.isEmpty() && !recent.peekFirst().isAfter(from)) {
			recent.removeFirst();
		}
	}

	private static String key(String address) {
		return address == null || address.isBlank() ? "unknown" : address.trim();
	}

}
