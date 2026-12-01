package ch.paynash.pos.settings;

import java.util.Set;

/**
 * The single settings row: features, template, and terms (change configurable-business-features, design D1) and the
 * business details (spec venue-mode). Business details are null until an admin enters them.
 */
public record Settings(Set<Feature> features, Template template, Terms terms, String businessName, String street,
		String postalCode, String city, String phone, String email, String website, String iban, String accountHolder,
		boolean vatEnabled, String vatUid, String logoRef, boolean logoOnReceipts, boolean logoOnTickets) {

	/** Whether new production and STORNO tickets get the logo row (change add-business-logo, design D6). */
	public boolean ticketLogo() {
		return logoRef != null && logoOnTickets;
	}

	/** Whether a test print gets the logo row: a logo is set and either switch is on. */
	public boolean testPrintLogo() {
		return logoRef != null && (logoOnTickets || logoOnReceipts);
	}

	public boolean has(Feature feature) {
		return features.contains(feature);
	}

	/** Names of the business details that invoices need but are still missing (spec venue-mode). */
	public java.util.List<String> missingInvoiceDetails() {
		var missing = new java.util.ArrayList<String>();
		if (businessName == null) {
			missing.add("business name");
		}
		if (street == null || postalCode == null || city == null) {
			missing.add("business address");
		}
		return missing;
	}

}
