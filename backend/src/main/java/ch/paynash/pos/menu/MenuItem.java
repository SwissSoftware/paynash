package ch.paynash.pos.menu;

/** {@code durationMin} is optional for any item; {@code vatRatePermille} is in tenths of a percent (81 = 8.1 %). */
public record MenuItem(long id, long categoryId, String name, int priceRappen, String description,
		int displayOrder, boolean active, String imageRef, Integer durationMin, int vatRatePermille) {
}
