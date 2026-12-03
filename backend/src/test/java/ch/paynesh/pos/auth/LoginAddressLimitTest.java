package ch.paynesh.pos.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import ch.paynesh.pos.staff.Role;
import ch.paynesh.pos.support.IntegrationTest;

/** Spec staff-access, "Brute-force protection": the limit per network address (change cloud-hosting). */
class LoginAddressLimitTest extends IntegrationTest {

	private static final String ATTACKER = "203.0.113.7";

	private static final String RESTAURANT = "198.51.100.20";

	@BeforeEach
	void accounts() {
		createStaff("anna", Role.WAITER, "4711");
		for (int i = 0; i < 25; i++) {
			createStaff("user" + i, Role.WAITER, "4711");
		}
	}

	private ResultActions attempt(String address, String username, String pin) throws Exception {
		return mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
			.content(json("username", username, "pin", pin))
			.with(request -> {
				request.setRemoteAddr(address);
				return request;
			}));
	}

	/** 20 failed logins for different accounts, so no single account is locked. */
	private void failTwentyTimes(String address) throws Exception {
		for (int i = 0; i < LoginAddressLimit.MAX_FAILURES; i++) {
			attempt(address, "user" + i, "0000").andExpect(status().isUnauthorized());
		}
	}

	@Test
	void manyAccountsTriedFromOneAddressBlockThatAddressEvenWithCorrectCredentials() throws Exception {
		failTwentyTimes(ATTACKER);

		attempt(ATTACKER, "anna", "4711").andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.detail").value("Invalid credentials"));
		attempt(ATTACKER, "anna", "0000").andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.detail").value("Invalid credentials"));

		clock.advance(Duration.ofMinutes(14));
		attempt(ATTACKER, "anna", "4711").andExpect(status().isUnauthorized());

		clock.advance(Duration.ofMinutes(1).plusSeconds(1));
		attempt(ATTACKER, "anna", "4711").andExpect(status().isOk());
	}

	@Test
	void otherAddressesAreUnaffected() throws Exception {
		failTwentyTimes(ATTACKER);

		attempt(RESTAURANT, "anna", "4711").andExpect(status().isOk());
	}

	@Test
	void failuresOutsideTheWindowDoNotCount() throws Exception {
		for (int i = 0; i < LoginAddressLimit.MAX_FAILURES - 1; i++) {
			attempt(ATTACKER, "user" + i, "0000").andExpect(status().isUnauthorized());
		}
		clock.advance(LoginAddressLimit.WINDOW.plusSeconds(1));
		attempt(ATTACKER, "user19", "0000").andExpect(status().isUnauthorized());

		attempt(ATTACKER, "anna", "4711").andExpect(status().isOk());
	}

	@Test
	void successfulLoginsDoNotCount() throws Exception {
		for (int i = 0; i < 30; i++) {
			attempt(RESTAURANT, "user" + (i % 25), "4711").andExpect(status().isOk());
		}
		for (int i = 0; i < LoginAddressLimit.MAX_FAILURES - 1; i++) {
			attempt(RESTAURANT, "user" + i, "0000").andExpect(status().isUnauthorized());
		}

		attempt(RESTAURANT, "anna", "4711").andExpect(status().isOk());
	}

}
