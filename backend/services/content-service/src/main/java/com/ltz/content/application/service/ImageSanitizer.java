package com.ltz.content.application.service;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Iterator;
import java.util.Objects;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.ltz.content.domain.entity.ContentImage;
import com.ltz.content.domain.exception.ImageProcessingBusyException;
import com.ltz.content.domain.exception.InvalidImageException;
import com.ltz.content.domain.exception.InvalidImageException.Reason;

/**
 * Yüklenen görseli sunucuda doğrular: dosya adı/Content-Type yerine içeriğin gerçek biçimine bakar (yalnız JPEG ve PNG;
 * SVG, HTML, GIF ve diğer her şey reddedilir), boyut/piksel sınırını çözmeden önce uygular ve görseli yeniden kodlar.
 * Yeniden kodlama EXIF/konum ve diğer gömülü metadata'yı ile polyglot yükleri atar; JPEG'in EXIF yönü atılmadan önce
 * piksellere uygulanır. Bellek sınırlı kalsın diye aynı anda en çok {@code concurrency} görsel işlenir.
 */
@Component
public class ImageSanitizer {

	public record SanitizedImage(byte[] content, String mimeType, int width, int height) {

		@Override
		public boolean equals(Object other) {
			return other instanceof SanitizedImage(byte[] otherContent, String otherMimeType, int otherWidth, int otherHeight)
					&& Arrays.equals(content, otherContent)
					&& Objects.equals(mimeType, otherMimeType)
					&& width == otherWidth && height == otherHeight;
		}

		@Override
		public int hashCode() {
			return Objects.hash(Arrays.hashCode(content), mimeType, width, height);
		}

		@Override
		public String toString() {
			return "SanitizedImage[mimeType=" + mimeType + ", " + width + "x" + height + ", size=" + content.length + "]";
		}
	}

	private static final int DEFAULT_CONCURRENCY = 2;
	private static final long BUSY_WAIT_SECONDS = 3;

	private final Semaphore slots;
	private final long busyWaitMillis;

	@Autowired
	public ImageSanitizer(@Value("${ltz.content.image.concurrency:2}") int concurrency) {
		this(concurrency, TimeUnit.SECONDS.toMillis(BUSY_WAIT_SECONDS));
	}

	ImageSanitizer(int concurrency, long busyWaitMillis) {
		this.slots = new Semaphore(concurrency);
		this.busyWaitMillis = busyWaitMillis;
	}

	ImageSanitizer() {
		this(DEFAULT_CONCURRENCY, TimeUnit.SECONDS.toMillis(BUSY_WAIT_SECONDS));
	}

	public SanitizedImage sanitize(byte[] upload) {
		if (upload == null || upload.length == 0) {
			throw new InvalidImageException(Reason.EMPTY);
		}
		if (upload.length > ContentImage.MAX_SIZE_BYTES) {
			throw new InvalidImageException(Reason.TOO_LARGE);
		}
		acquireSlot();
		try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(upload))) {
			return reencode(input, upload);
		} catch (IOException | RuntimeException exception) {
			throw exception instanceof InvalidImageException invalid
					? invalid
					: new InvalidImageException(Reason.CORRUPT, exception);
		} finally {
			slots.release();
		}
	}

	private void acquireSlot() {
		try {
			if (!slots.tryAcquire(busyWaitMillis, TimeUnit.MILLISECONDS)) {
				throw new ImageProcessingBusyException();
			}
		} catch (InterruptedException _) {
			Thread.currentThread().interrupt();
			throw new ImageProcessingBusyException();
		}
	}

	private SanitizedImage reencode(ImageInputStream input, byte[] upload) throws IOException {
		ImageReader reader = pickReader(input);
		try {
			reader.setInput(input, true, true);
			int width = reader.getWidth(0);
			int height = reader.getHeight(0);
			if (width <= 0 || height <= 0 || width > ContentImage.MAX_SIDE_PIXELS || height > ContentImage.MAX_SIDE_PIXELS
					|| (long) width * height > ContentImage.MAX_PIXELS) {
				throw new InvalidImageException(Reason.DIMENSIONS_EXCEEDED);
			}
			boolean png = "png".equalsIgnoreCase(reader.getFormatName());
			BufferedImage decoded = png ? reader.read(0)
					: ExifOrientation.apply(reader.read(0), ExifOrientation.read(upload));
			byte[] encoded = png ? encodePng(decoded) : encodeJpeg(decoded);
			if (encoded.length > ContentImage.MAX_SIZE_BYTES) {
				throw new InvalidImageException(Reason.TOO_LARGE);
			}
			return new SanitizedImage(encoded, png ? "image/png" : "image/jpeg", decoded.getWidth(), decoded.getHeight());
		} finally {
			reader.dispose();
		}
	}

	private ImageReader pickReader(ImageInputStream input) throws IOException {
		Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
		while (readers.hasNext()) {
			ImageReader reader = readers.next();
			String format = reader.getFormatName().toLowerCase();
			if ("jpeg".equals(format) || "png".equals(format)) {
				return reader;
			}
			reader.dispose();
		}
		throw new InvalidImageException(Reason.UNSUPPORTED_TYPE);
	}

	private byte[] encodePng(BufferedImage image) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		if (!ImageIO.write(image, "png", out)) {
			throw new InvalidImageException(Reason.CORRUPT);
		}
		return out.toByteArray();
	}

	private byte[] encodeJpeg(BufferedImage image) throws IOException {
		BufferedImage rgb = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
		Graphics2D graphics = rgb.createGraphics();
		try {
			graphics.drawImage(image, 0, 0, Color.WHITE, null);
		} finally {
			graphics.dispose();
		}
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		if (!ImageIO.write(rgb, "jpeg", out)) {
			throw new InvalidImageException(Reason.CORRUPT);
		}
		return out.toByteArray();
	}
}
