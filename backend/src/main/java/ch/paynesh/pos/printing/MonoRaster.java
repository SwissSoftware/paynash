package ch.paynesh.pos.printing;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import ch.paynesh.pos.common.ImageFiles;

/**
 * A 1-bit raster for ePOS-Print {@code <image mode="mono">} (change add-business-logo, design D6): the image scaled
 * to fit the box (never up), transparency on white, greyscale, Floyd–Steinberg dithering. One bit per dot, 1 = black,
 * packed MSB-first, every row padded to full bytes.
 */
public record MonoRaster(int width, int height, byte[] data) {

	/** About 48 mm of the 72 mm printable width of 80 mm paper. */
	public static final int MAX_WIDTH = 384;

	/** About 25 mm. */
	public static final int MAX_HEIGHT = 200;

	public static MonoRaster of(BufferedImage source) {
		return of(source, MAX_WIDTH, MAX_HEIGHT);
	}

	public static MonoRaster of(BufferedImage source, int maxWidth, int maxHeight) {
		double scale = Math.min(1.0,
				Math.min((double) maxWidth / source.getWidth(), (double) maxHeight / source.getHeight()));
		int w = Math.max(1, (int) Math.round(source.getWidth() * scale));
		int h = Math.max(1, (int) Math.round(source.getHeight() * scale));
		BufferedImage scaled = ImageFiles.resizeTo(source, w, h);

		BufferedImage flat = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = flat.createGraphics();
		g.setColor(Color.WHITE);
		g.fillRect(0, 0, w, h);
		g.drawImage(scaled, 0, 0, null);
		g.dispose();

		float[] grey = new float[w * h];
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int rgb = flat.getRGB(x, y);
				grey[y * w + x] = 0.299f * ((rgb >> 16) & 0xFF) + 0.587f * ((rgb >> 8) & 0xFF) + 0.114f * (rgb & 0xFF);
			}
		}

		int bytesPerRow = (w + 7) / 8;
		byte[] data = new byte[bytesPerRow * h];
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int i = y * w + x;
				float old = grey[i];
				boolean black = old < 128;
				float error = old - (black ? 0 : 255);
				if (black) {
					data[y * bytesPerRow + x / 8] |= (byte) (0x80 >>> (x % 8));
				}
				if (x + 1 < w) {
					grey[i + 1] += error * 7 / 16;
				}
				if (y + 1 < h) {
					if (x > 0) {
						grey[i + w - 1] += error * 3 / 16;
					}
					grey[i + w] += error * 5 / 16;
					if (x + 1 < w) {
						grey[i + w + 1] += error * 1 / 16;
					}
				}
			}
		}
		return new MonoRaster(w, h, data);
	}

	/** Whether the dot at (x, y) is black. */
	public boolean black(int x, int y) {
		return (data[y * ((width + 7) / 8) + x / 8] & (0x80 >>> (x % 8))) != 0;
	}

}
