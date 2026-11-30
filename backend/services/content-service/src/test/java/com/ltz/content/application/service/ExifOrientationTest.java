package com.ltz.content.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.image.BufferedImage;
import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.ltz.content.TestImages;
import com.ltz.content.domain.exception.ImageProcessingBusyException;

/** EXIF yönünün sekiz değeri ve eşzamanlı görsel işleme sınırı. */
class ExifOrientationTest {

	private static final int MARK = 0xFF00FF00;

	/** 4x2 görselde sol üst pikselin her yön değerinde gitmesi gereken yer ve sonuç boyutu (EXIF 2.3, etiket 0x0112). */
	@ParameterizedTest
	@CsvSource({ "1,4,2,0,0", "2,4,2,3,0", "3,4,2,3,1", "4,4,2,0,1", "5,2,4,0,0", "6,2,4,1,0", "7,2,4,1,3", "8,2,4,0,3" })
	void everyOrientationMovesTheTopLeftPixelToItsPlace(int orientation, int width, int height, int x, int y) {
		BufferedImage source = new BufferedImage(4, 2, BufferedImage.TYPE_INT_RGB);
		source.setRGB(0, 0, MARK);

		BufferedImage result = ExifOrientation.apply(source, orientation);

		assertThat(result.getWidth()).isEqualTo(width);
		assertThat(result.getHeight()).isEqualTo(height);
		assertThat(result.getRGB(x, y)).isEqualTo(MARK);
	}

	@Test
	void theTagIsReadFromTheJpegAndBrokenDataMeansUpright() throws IOException {
		byte[] jpeg = TestImages.jpegWithOrientation(16, 8, 8);

		assertThat(ExifOrientation.read(jpeg)).isEqualTo(8);
		assertThat(ExifOrientation.read(TestImages.jpeg(8, 8))).isEqualTo(ExifOrientation.UPRIGHT);
		assertThat(ExifOrientation.read(java.util.Arrays.copyOf(jpeg, 20))).isEqualTo(ExifOrientation.UPRIGHT);
		assertThat(ExifOrientation.read(TestImages.jpegWithOrientation(16, 8, 42))).isEqualTo(ExifOrientation.UPRIGHT);
		assertThat(ExifOrientation.read(new byte[] { (byte) 0xFF, (byte) 0xD8 })).isEqualTo(ExifOrientation.UPRIGHT);
	}

	@Test
	void processingBeyondTheConcurrencyLimitIsRefusedInsteadOfExhaustingMemory() throws IOException {
		byte[] upload = TestImages.png(4, 4);

		ImageSanitizer full = new ImageSanitizer(0, 0);
		assertThatThrownBy(() -> full.sanitize(upload))
				.isInstanceOf(ImageProcessingBusyException.class);
		ImageSanitizer single = new ImageSanitizer(1, 0);
		// Her işlemden sonra yer geri verilir; hatalı görsel de yeri tutmaz.
		assertThatThrownBy(() -> single.sanitize(new byte[] { 1, 2, 3 })).isNotInstanceOf(ImageProcessingBusyException.class);
		assertThat(single.sanitize(upload).width()).isEqualTo(4);
		assertThat(single.sanitize(upload).width()).isEqualTo(4);
	}
}
