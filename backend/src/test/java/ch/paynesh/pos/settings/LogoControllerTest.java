package ch.paynesh.pos.settings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;

import ch.paynesh.pos.common.ImageFiles;
import ch.paynesh.pos.support.IntegrationTest;
import ch.paynesh.pos.support.TestImages;

/** {@code GET /logos/{ref}} (change add-business-logo, design D1). */
class LogoControllerTest extends IntegrationTest {

	@Autowired
	LogoStore logos;

	@Test
	void logosArePublicAndCachedForever() throws Exception {
		String ref = logos.store(TestImages.image(120, 60, "png"));
		byte[] body = mvc.perform(get("/logos/" + ref))
			.andExpect(status().isOk())
			.andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/png"))
			.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "max-age=31536000, public, immutable"))
			.andReturn()
			.getResponse()
			.getContentAsByteArray();
		assertThat(ImageFiles.isPng(body)).isTrue();
		mvc.perform(head("/logos/" + ref)).andExpect(status().isOk());
	}

	@Test
	void unknownOrInvalidRefsAreNotFound() throws Exception {
		mvc.perform(get("/logos/0123456789abcdef0123456789abcdef.png")).andExpect(status().isNotFound());
		mvc.perform(get("/logos/notalogo.txt")).andExpect(status().isNotFound());
		mvc.perform(get("/logos/..%2Fapplication.yml")).andExpect(status().is4xxClientError());
	}

}
