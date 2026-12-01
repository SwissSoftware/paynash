package ch.paynash.pos.printing;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import ch.paynash.pos.common.ApiException;

/**
 * Whether this installation reaches printers itself (spec ticket-printing, "Direct printing only in the restaurant
 * network"; change cloud-hosting, design D5). On-site installations do; hosted ones run with
 * {@code pos.printing.direct=false}: tickets stay queued, nothing is sent to printer addresses, and no network is
 * searched.
 */
@Component
public class DirectPrinting {

	static final String TEST_PRINT_OFF = "Printing needs a device in the restaurant";

	static final String SEARCH_OFF = "Searching for printers is only available on a device in the restaurant";

	private final boolean enabled;

	public DirectPrinting(@Value("${pos.printing.direct:true}") boolean enabled) {
		this.enabled = enabled;
	}

	public boolean enabled() {
		return enabled;
	}

	/** Rejects the request with 409 and {@code message} while direct printing is off. */
	void require(String message) {
		if (!enabled) {
			throw ApiException.conflict(message);
		}
	}

}
