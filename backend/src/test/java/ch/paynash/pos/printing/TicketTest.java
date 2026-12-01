package ch.paynash.pos.printing;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

/** Storage format of tickets, including the logo row (change add-business-logo, design D6). */
class TicketTest {

	private static final String LOGO = "0123456789abcdef0123456789abcdef.png";

	@Test
	void imageRowsRoundTrip() {
		var ticket = new Ticket(List.of(new Ticket.Row(true, "Table 1"), Ticket.Row.image(LOGO),
				new Ticket.Row(false, "@ not an image"), new Ticket.Row(false, "")));
		String content = ticket.encode();
		assertThat(content).isEqualTo("# Table 1\n@ " + LOGO + "\n  @ not an image\n  ");
		assertThat(Ticket.decode(content)).isEqualTo(ticket);
		assertThat(Ticket.decode(content).rows().get(1).isImage()).isTrue();
		assertThat(Ticket.decode(content).rows().get(2).isImage()).isFalse();
	}

	@Test
	void oldContentDecodesUnchanged() {
		String old = "# KITCHEN 0001\n# Table 12\n  " + "-".repeat(48) + "\n# 1 x Margherita\n  \n  Vielen Dank!";
		Ticket ticket = Ticket.decode(old);
		assertThat(ticket.rows()).noneMatch(Ticket.Row::isImage);
		assertThat(ticket.rows()).extracting(Ticket.Row::text)
			.containsExactly("KITCHEN 0001", "Table 12", "-".repeat(48), "1 x Margherita", "", "Vielen Dank!");
		assertThat(ticket.encode()).isEqualTo(old);
	}

	@Test
	void numberedReprintAndRelabelKeepTheLogoBelowTheNumber() {
		Ticket content = Ticket.builder().image(LOGO).large("Table 1").build();
		Ticket numbered = content.numbered("Bar", 142);
		assertThat(numbered.encode()).isEqualTo("# BAR 0142\n@ " + LOGO + "\n# Table 1");
		assertThat(numbered.relabeled("Kitchen", 7).encode()).isEqualTo("# KITCHEN 0007\n@ " + LOGO + "\n# Table 1");
		assertThat(Ticket.decode(numbered.encode()).asReprint().encode())
			.isEqualTo("# *** REPRINT ***\n# BAR 0142\n@ " + LOGO + "\n# Table 1");
	}

}
