package ch.paynesh.pos.settings;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * The business name without login, so the app can confirm a business code before connecting (spec
 * hosted-installations, "Business name for the app"; change cloud-hosting, design D6). Answers nothing else.
 */
@RestController
@Tag(name = "Installation")
public class InstallationController {

	private final SettingsService settings;

	private final String businessCode;

	public InstallationController(SettingsService settings, @Value("${pos.business-code:}") String businessCode) {
		this.settings = settings;
		this.businessCode = businessCode;
	}

	public record InstallationView(String businessName) {
	}

	@GetMapping("/installation")
	@SecurityRequirements
	@Operation(summary = "The business name of this installation, without login",
			description = "The business name from the settings; while none is set, the business code of a hosted "
					+ "installation, else an empty string.")
	public InstallationView installation() {
		String name = settings.get().businessName();
		return new InstallationView(name != null && !name.isBlank() ? name : businessCode);
	}

}
