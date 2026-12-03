package ch.paynesh.pos.printing;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.awt.image.BufferedImage;

import org.junit.jupiter.api.Test;

/** The 1-bit logo raster (change add-business-logo, design D6). */
class MonoRasterTest {

	@Test
	void transparentIsWhiteAndBlackIsPrintedMsbFirstWithRowPadding() {
		var image = new BufferedImage(10, 2, BufferedImage.TYPE_INT_ARGB);
		image.setRGB(0, 0, Color.BLACK.getRGB());
		image.setRGB(9, 1, Color.BLACK.getRGB());
		MonoRaster raster = MonoRaster.of(image);

		assertThat(raster.width()).isEqualTo(10);
		assertThat(raster.height()).isEqualTo(2);
		assertThat(raster.data()).containsExactly(0x80, 0x00, 0x00, 0x40);
		assertThat(raster.black(0, 0)).isTrue();
		assertThat(raster.black(1, 0)).isFalse();
		assertThat(raster.black(9, 1)).isTrue();
	}

	@Test
	void midGreyIsDitheredToAboutHalfTheDots() {
		var image = new BufferedImage(100, 100, BufferedImage.TYPE_INT_RGB);
		var g = image.createGraphics();
		g.setColor(new Color(128, 128, 128));
		g.fillRect(0, 0, 100, 100);
		g.dispose();
		MonoRaster raster = MonoRaster.of(image);
		int black = 0;
		for (int y = 0; y < 100; y++) {
			for (int x = 0; x < 100; x++) {
				black += raster.black(x, y) ? 1 : 0;
			}
		}
		assertThat(black).isBetween(4000, 6000);
	}

	@Test
	void fitsTheBoxWithoutUpscaling() {
		assertThat(MonoRaster.of(new BufferedImage(1200, 300, BufferedImage.TYPE_INT_RGB)).width()).isEqualTo(384);
		assertThat(MonoRaster.of(new BufferedImage(1200, 300, BufferedImage.TYPE_INT_RGB)).height()).isEqualTo(96);
		assertThat(MonoRaster.of(new BufferedImage(100, 50, BufferedImage.TYPE_INT_RGB)).width()).isEqualTo(100);
	}

}
