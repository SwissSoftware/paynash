package ch.paynash.pos.settings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static ch.paynash.pos.support.TestImages.encode;
import static ch.paynash.pos.support.TestImages.image;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ch.paynash.pos.common.ApiException;
import ch.paynash.pos.common.ImageFiles;

class LogoStoreTest {

	@TempDir
	Path dir;

	private LogoStore store;

	@BeforeEach
	void setUp() {
		store = new LogoStore(dir);
	}

	@Test
	void pngJpegAndWebpAreAcceptedAndStoredAsPng() throws Exception {
		for (String format : new String[] { "png", "jpg", "webp" }) {
			String ref = store.store(image(200, 100, format));
			assertThat(ref).matches("[0-9a-f]{32}\\.png");
			assertThat(dir.resolve("logos").resolve(ref)).exists();
			assertThat(ImageFiles.isPng(store.read(ref).orElseThrow())).isTrue();
		}
	}

	@Test
	void pdfAndSvgAreRejected() {
		byte[] pdf = "%PDF-1.4\n1 0 obj << /Type /Catalog >> endobj\n%%EOF".getBytes(StandardCharsets.US_ASCII);
		byte[] svg = "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"10\" height=\"10\"/>"
			.getBytes(StandardCharsets.UTF_8);
		for (byte[] file : new byte[][] { pdf, svg }) {
			assertThatThrownBy(() -> store.store(file)).isInstanceOf(ApiException.class)
				.satisfies(ex -> assertThat(((ApiException) ex).fieldErrors())
					.containsEntry("file", "Only JPEG, PNG and WebP images are accepted"));
		}
	}

	@Test
	void filesOver5MbAreRejected() throws Exception {
		byte[] big = Arrays.copyOf(image(100, 100, "png"), 5 * 1024 * 1024 + 1);
		assertThatThrownBy(() -> store.store(big)).isInstanceOf(ApiException.class)
			.satisfies(ex -> assertThat(((ApiException) ex).fieldErrors()).containsEntry("file",
					"Image must be at most 5 MB"));
	}

	@Test
	void largeImagesAreScaledTo1200Px() throws Exception {
		BufferedImage stored = decode(store.store(image(3000, 1500, "png")));
		assertThat(stored.getWidth()).isEqualTo(1200);
		assertThat(stored.getHeight()).isEqualTo(600);
	}

	@Test
	void smallImagesAreNotUpscaled() throws Exception {
		BufferedImage stored = decode(store.store(image(300, 120, "png")));
		assertThat(stored.getWidth()).isEqualTo(300);
		assertThat(stored.getHeight()).isEqualTo(120);
	}

	@Test
	void transparencyIsKept() throws Exception {
		BufferedImage source = new BufferedImage(40, 20, BufferedImage.TYPE_INT_ARGB);
		source.setRGB(5, 5, new Color(255, 0, 0, 255).getRGB());
		BufferedImage stored = decode(store.store(encode(source, "png")));
		assertThat(stored.getColorModel().hasAlpha()).isTrue();
		assertThat(stored.getRGB(0, 0) >>> 24).isZero();
		assertThat(stored.getRGB(5, 5)).isEqualTo(new Color(255, 0, 0, 255).getRGB());
	}

	@Test
	void invalidOrUnknownRefsReturnEmpty() {
		assertThat(store.find("../application.yml")).isEmpty();
		assertThat(store.find("notalogo.txt")).isEmpty();
		assertThat(store.find(null)).isEmpty();
		assertThat(store.read("0123456789abcdef0123456789abcdef.png")).isEmpty();
	}

	@Test
	void deleteRemovesTheFile() throws Exception {
		String ref = store.store(image(50, 50, "png"));
		store.delete(ref);
		assertThat(store.find(ref)).isEmpty();
	}

	private BufferedImage decode(String ref) throws Exception {
		return ImageIO.read(new ByteArrayInputStream(store.read(ref).orElseThrow()));
	}

}
