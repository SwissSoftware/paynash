package ch.paynash.pos.menu;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.regex.Pattern;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import ch.paynash.pos.common.ImageFiles;

/**
 * Validates uploaded images, stores a WebP display version (max 512 px) under a content-hash file name, and drops
 * the original (design D8).
 */
@Component
public class ImageStore {

	static final int MAX_UPLOAD_BYTES = ImageFiles.MAX_UPLOAD_BYTES;

	static final int MAX_EDGE_PX = 512;

	private static final Pattern REF = Pattern.compile("[0-9a-f]{32}\\.webp");

	private final Path dir;

	public ImageStore(@Value("${pos.image-dir}") Path dir) {
		this.dir = dir.toAbsolutePath();
		try {
			Files.createDirectories(this.dir);
		}
		catch (IOException ex) {
			throw new UncheckedIOException("Cannot create image directory " + this.dir, ex);
		}
	}

	/** Validates, converts, and stores the image. Returns its reference (file name). */
	public String store(byte[] upload) {
		BufferedImage image = ImageFiles.validateAndDecode(upload);
		byte[] webp = encodeWebp(ImageFiles.resize(image, MAX_EDGE_PX));
		String ref = ImageFiles.contentName(webp, "webp");
		ImageFiles.writeOnce(dir, ref, webp);
		return ref;
	}

	public Optional<Path> find(String ref) {
		if (ref == null || !REF.matcher(ref).matches()) {
			return Optional.empty();
		}
		Path path = dir.resolve(ref);
		return Files.isRegularFile(path) ? Optional.of(path) : Optional.empty();
	}

	public void delete(String ref) {
		find(ref).ifPresent(path -> {
			try {
				Files.deleteIfExists(path);
			}
			catch (IOException ex) {
				throw new UncheckedIOException(ex);
			}
		});
	}

	static boolean isWebp(byte[] b) {
		return ImageFiles.isWebp(b);
	}

	private static byte[] encodeWebp(BufferedImage image) {
		ImageWriter writer = ImageIO.getImageWritersByMIMEType("image/webp").next();
		try (var bytes = new ByteArrayOutputStream(); var out = new MemoryCacheImageOutputStream(bytes)) {
			ImageWriteParam param = writer.getDefaultWriteParam();
			param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
			param.setCompressionType(param.getCompressionTypes()[0]); // lossy
			param.setCompressionQuality(0.8f);
			writer.setOutput(out);
			writer.write(null, new IIOImage(image, null, null), param);
			out.flush();
			return bytes.toByteArray();
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
		finally {
			writer.dispose();
		}
	}

}
