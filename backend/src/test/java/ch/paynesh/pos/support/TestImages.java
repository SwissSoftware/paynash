package ch.paynesh.pos.support;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.concurrent.ThreadLocalRandom;

import javax.imageio.ImageIO;

/** Small encoded test images: a white background with a randomly coloured oval, so each call gives new bytes. */
public final class TestImages {

	private TestImages() {
	}

	public static byte[] image(int w, int h, String format) {
		BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
		var g = image.createGraphics();
		g.setColor(Color.WHITE);
		g.fillRect(0, 0, w, h);
		g.setColor(new Color(ThreadLocalRandom.current().nextInt(0x1000000)));
		g.fillOval(w / 4, h / 4, Math.max(1, w / 2), Math.max(1, h / 2));
		g.dispose();
		return encode(image, format);
	}

	public static byte[] png(int w, int h) {
		return image(w, h, "png");
	}

	public static byte[] encode(BufferedImage image, String format) {
		try {
			var out = new ByteArrayOutputStream();
			if (!ImageIO.write(image, format, out)) {
				throw new IllegalStateException("No writer for " + format);
			}
			return out.toByteArray();
		}
		catch (java.io.IOException ex) {
			throw new java.io.UncheckedIOException(ex);
		}
	}

}
