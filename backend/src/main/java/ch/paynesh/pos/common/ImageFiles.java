package ch.paynesh.pos.common;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/**
 * Shared checks and conversions for uploaded images: size limit, magic bytes, decoding with a pixel guard, and
 * step-wise down-scaling. Errors are {@code file} validation errors.
 */
public final class ImageFiles {

	public static final int MAX_UPLOAD_BYTES = 5 * 1024 * 1024;

	/** Guards against small files that decode to huge bitmaps. */
	private static final long MAX_SOURCE_PIXELS = 50_000_000L;

	private ImageFiles() {
	}

	/** Checks the upload size and type and decodes it. */
	public static BufferedImage validateAndDecode(byte[] upload) {
		if (upload.length > MAX_UPLOAD_BYTES) {
			throw reject("Image must be at most 5 MB");
		}
		if (!isJpeg(upload) && !isPng(upload) && !isWebp(upload)) {
			throw reject("Only JPEG, PNG and WebP images are accepted");
		}
		return decode(upload);
	}

	public static boolean isJpeg(byte[] b) {
		return b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
	}

	public static boolean isPng(byte[] b) {
		byte[] sig = { (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n' };
		return b.length >= 8 && Arrays.equals(Arrays.copyOf(b, 8), sig);
	}

	public static boolean isWebp(byte[] b) {
		return b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F' && b[8] == 'W'
				&& b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
	}

	/** Decodes the image; rejects it if it cannot be read or has more than 50 MP. */
	public static BufferedImage decode(byte[] data) {
		try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
			var readers = ImageIO.getImageReaders(in);
			if (!readers.hasNext()) {
				throw reject("The image could not be read");
			}
			ImageReader reader = readers.next();
			try {
				reader.setInput(in);
				if ((long) reader.getWidth(0) * reader.getHeight(0) > MAX_SOURCE_PIXELS) {
					throw reject("The image dimensions are too large");
				}
				return reader.read(0);
			}
			finally {
				reader.dispose();
			}
		}
		catch (IOException | RuntimeException ex) {
			if (ex instanceof ApiException api) {
				throw api;
			}
			throw reject("The image could not be read");
		}
	}

	/**
	 * Scales down so the longer edge is at most {@code maxEdge} px, never up; halves in steps for better quality.
	 * Returns an ARGB image.
	 */
	public static BufferedImage resize(BufferedImage source, int maxEdge) {
		int w = source.getWidth();
		int h = source.getHeight();
		double scale = Math.min(1.0, (double) maxEdge / Math.max(w, h));
		return resizeTo(source, Math.max(1, (int) Math.round(w * scale)), Math.max(1, (int) Math.round(h * scale)));
	}

	/** Scales to exactly the given size, halving in steps when shrinking. Returns an ARGB image. */
	public static BufferedImage resizeTo(BufferedImage source, int targetW, int targetH) {
		BufferedImage current = toArgb(source);
		while (current.getWidth() != targetW || current.getHeight() != targetH) {
			int nextW = current.getWidth() > targetW ? Math.max(targetW, current.getWidth() / 2) : targetW;
			int nextH = current.getHeight() > targetH ? Math.max(targetH, current.getHeight() / 2) : targetH;
			BufferedImage next = new BufferedImage(nextW, nextH, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = next.createGraphics();
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			g.drawImage(current, 0, 0, nextW, nextH, null);
			g.dispose();
			current = next;
		}
		return current;
	}

	public static BufferedImage toArgb(BufferedImage image) {
		if (image.getType() == BufferedImage.TYPE_INT_ARGB) {
			return image;
		}
		BufferedImage copy = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = copy.createGraphics();
		g.drawImage(image, 0, 0, null);
		g.dispose();
		return copy;
	}

	/** Content-hash file name: the first 32 hex digits of the SHA-256 plus the extension. */
	public static String contentName(byte[] data, String extension) {
		try {
			String hex = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
			return hex.substring(0, 32) + "." + extension;
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

	/** Writes the file atomically unless it already exists (content-addressed files never change). */
	public static void writeOnce(Path dir, String name, byte[] data) {
		Path target = dir.resolve(name);
		try {
			if (!Files.exists(target)) {
				Path tmp = Files.createTempFile(dir, "upload-", ".tmp");
				Files.write(tmp, data);
				Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			}
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	private static ApiException reject(String message) {
		return ApiException.validation("file", message);
	}

}
