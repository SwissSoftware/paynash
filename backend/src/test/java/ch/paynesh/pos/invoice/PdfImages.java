package ch.paynesh.pos.invoice;

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Pattern;

import org.openpdf.text.pdf.PRStream;
import org.openpdf.text.pdf.PdfDictionary;
import org.openpdf.text.pdf.PdfName;
import org.openpdf.text.pdf.PdfReader;

/** Reads the image XObjects of page 1 of a PDF and where they are drawn. */
final class PdfImages {

	/** An image drawn on the page: content hash of its pixel data and its box in points. */
	record Placed(String name, String hash, float x, float y, float width, float height) {
	}

	private static final Pattern DRAW = Pattern.compile(
			"(-?[\\d.]+) (-?[\\d.]+) (-?[\\d.]+) (-?[\\d.]+) (-?[\\d.]+) (-?[\\d.]+) cm\\s*/(\\S+) Do");

	private PdfImages() {
	}

	static List<Placed> images(byte[] pdf) throws Exception {
		var reader = new PdfReader(pdf);
		PdfDictionary resources = reader.getPageN(1).getAsDict(PdfName.RESOURCES);
		PdfDictionary xobjects = resources == null ? null : resources.getAsDict(PdfName.XOBJECT);
		String content = new String(reader.getPageContent(1), java.nio.charset.StandardCharsets.ISO_8859_1);
		var result = new ArrayList<Placed>();
		if (xobjects == null) {
			return result;
		}
		for (PdfName name : xobjects.getKeys()) {
			var stream = (PRStream) PdfReader.getPdfObject(xobjects.get(name));
			if (!PdfName.IMAGE.equals(stream.getAsName(PdfName.SUBTYPE))) {
				continue;
			}
			String hash = HexFormat.of()
				.formatHex(MessageDigest.getInstance("SHA-256").digest(PdfReader.getStreamBytesRaw(stream)));
			var m = DRAW.matcher(content);
			String n = name.toString().substring(1);
			float[] box = null;
			while (m.find()) {
				if (m.group(7).equals(n)) {
					box = new float[] { Float.parseFloat(m.group(5)), Float.parseFloat(m.group(6)),
							Float.parseFloat(m.group(1)), Float.parseFloat(m.group(4)) };
				}
			}
			if (box == null) {
				throw new AssertionError("Image " + n + " is not drawn on page 1");
			}
			result.add(new Placed(n, hash, box[0], box[1], box[2], box[3]));
		}
		return result;
	}

}
