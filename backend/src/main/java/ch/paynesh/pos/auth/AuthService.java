package ch.paynesh.pos.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ch.paynesh.pos.common.ApiException;
import ch.paynesh.pos.settings.Feature;
import ch.paynesh.pos.settings.SettingsService;
import ch.paynesh.pos.staff.Role;
import ch.paynesh.pos.staff.Staff;
import ch.paynesh.pos.staff.StaffRepository;

/** Login, logout, and session lookup (design D7). */
@Service
public class AuthService {

	static final Duration SESSION_LIFETIME = Duration.ofHours(12);

	/** A station stays logged in for a whole event day (harden-printing-for-events D6). */
	static final Duration STATION_SESSION_LIFETIME = Duration.ofHours(24);

	static final int MAX_FAILED_ATTEMPTS = 5;

	static final Duration LOCKOUT = Duration.ofMinutes(5);

	private static final Logger log = LoggerFactory.getLogger(AuthService.class);

	private final StaffRepository staff;

	private final SessionRepository sessions;

	private final PinService pins;

	private final Clock clock;

	private final SettingsService settings;

	private final LoginAddressLimit addressLimit;

	private final SecureRandom random = new SecureRandom();

	public AuthService(StaffRepository staff, SessionRepository sessions, PinService pins, Clock clock,
			SettingsService settings, LoginAddressLimit addressLimit) {
		this.staff = staff;
		this.sessions = sessions;
		this.pins = pins;
		this.clock = clock;
		this.settings = settings;
		this.addressLimit = addressLimit;
	}

	public record LoginResult(String token, Instant expiresAt, Staff staff) {
	}

	/**
	 * Every failure answers with the same message, so callers cannot tell whether a username exists, is
	 * deactivated, or is locked, or whether its address is blocked. The failed-attempt counter must be committed even
	 * though the login fails, so {@link ApiException} does not roll back. {@code address} is the caller's network
	 * address; failures from it count toward {@link LoginAddressLimit}.
	 */
	@Transactional(noRollbackFor = ApiException.class)
	public LoginResult login(String username, String pin, String address) {
		Instant now = clock.instant();
		if (addressLimit.blocked(address, now)) {
			pins.burnTimeForUnknownUser(pin);
			throw invalidCredentials();
		}
		Staff account;
		try {
			account = verify(username, pin, now, AuthService::invalidCredentials);
		}
		catch (ApiException ex) {
			addressLimit.failed(address, now);
			throw ex;
		}
		if (account.role() == Role.STATION && !settings.enabled(Feature.STATIONS)) {
			// No station view while stations are off (spec staff-access, "Station in a salon").
			throw new ApiException(HttpStatus.FORBIDDEN, "Station accounts cannot log in while stations are off");
		}
		sessions.deleteExpired(now);
		String token = newToken();
		Instant expiresAt = now.plus(account.role() == Role.STATION ? STATION_SESSION_LIFETIME : SESSION_LIFETIME);
		sessions.insert(hashToken(token), account.id(), now, expiresAt);
		return new LoginResult(token, expiresAt, account);
	}

	/**
	 * Confirms a cancellation at a station with a staff member's own username and PIN (harden-printing-for-events
	 * D7). Only active admin and waiter accounts can confirm. Wrong PINs count toward the same lockout as logins. The
	 * answer is 400, not 401, so the station's own session is not mistaken for expired.
	 */
	@Transactional(noRollbackFor = ApiException.class)
	public Staff confirm(String username, String pin) {
		Staff account = verify(username, pin, clock.instant(), AuthService::wrongConfirmation);
		if (account.role() == Role.STATION) {
			throw wrongConfirmation();
		}
		return account;
	}

	/** Checks username and PIN, counting failures and locking the account after too many. */
	private Staff verify(String username, String pin, Instant now, Supplier<ApiException> failure) {
		Staff account = staff.findByUsername(username == null ? "" : username.trim()).orElse(null);
		if (account == null || !account.active() || account.isLockedAt(now)) {
			pins.burnTimeForUnknownUser(pin);
			throw failure.get();
		}
		if (!pins.matches(pin, account.pinHash())) {
			if (staff.incrementFailedAttempts(account.id()) >= MAX_FAILED_ATTEMPTS) {
				staff.lock(account.id(), now.plus(LOCKOUT));
				log.warn("Account '{}' locked for {} after {} failed PIN attempts", account.username(), LOCKOUT,
						MAX_FAILED_ATTEMPTS);
			}
			throw failure.get();
		}
		staff.resetFailedLogins(account.id());
		return account;
	}

	/**
	 * The session's staff member, or empty if the session is invalid. Station sessions count as invalid while stations
	 * are off, so a logged-in station returns to the login screen on its next request without its session being
	 * deleted (change configurable-business-features, design D6).
	 */
	public Optional<AuthenticatedStaff> authenticate(String token) {
		return sessions.findValid(hashToken(token), clock.instant())
			.filter(staff -> staff.role() != Role.STATION || settings.enabled(Feature.STATIONS));
	}

	public void logout(AuthenticatedStaff current) {
		sessions.delete(current.tokenHash());
	}

	private String newToken() {
		byte[] bytes = new byte[32];
		random.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	static String hashToken(String token) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private static ApiException invalidCredentials() {
		return new ApiException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
	}

	static final String WRONG_CONFIRMATION = "Wrong username or PIN";

	private static ApiException wrongConfirmation() {
		return ApiException.validation("pin", WRONG_CONFIRMATION);
	}

}
