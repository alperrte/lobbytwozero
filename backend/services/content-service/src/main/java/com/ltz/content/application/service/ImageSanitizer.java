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
import com.ltz.content.domain.enums.ImageRejectionReason;
import com.ltz.content.domain.exception.ImageProcessingBusyException;
import com.ltz.content.domain.exception.InvalidImageException;

/**
 * Yüklenen görseli sunucuda doğrular: dosya adı/Content-Type yerine içeriğin gerçek biçimine bakar (yalnız JPEG ve PNG;
 * SVG, HTML, GIF ve diğer her şey reddedilir), boyut/piksel sınırını çözmeden önce uygular ve görseli yeniden kodlar.
 * Yeniden kodlama EXIF/konum gibi gömülü metadata'yı ve polyglot yükleri (görsel gibi görünen ama başka bir biçimi de
 * taşıyan dosyalar) atar; JPEG'in EXIF yönü atılmadan önce piksellere uygulanır. Bellek sınırlı kalsın diye aynı anda en
 * çok {@code concurrency} görsel işlenir.
 */
@Component
public class ImageSanitizer {

	/**
	 * Temizlenmiş görsel: yeniden kodlanmış baytlar, gerçek MIME türü ve piksel ölçüleri. Dizi alanı olduğundan eşitlik,
	 * {@code hashCode} ve {@code toString} bayt içeriğine göre elle yazılmıştır ({@code toString} baytları basmaz).
	 */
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

	/** Aynı anda işlenen görsel sayısı (varsayılan); görsel çözme belleği çok tüketir, bu yüzden küçüktür. */
	private static final int DEFAULT_CONCURRENCY = 2;
	/** Boş yuva için en çok bu kadar beklenir; dolarsa istek {@link ImageProcessingBusyException} ile 503 alır. */
	private static final long BUSY_WAIT_SECONDS = 3;

	private final Semaphore slots;
	private final long busyWaitMillis;

	@Autowired
	public ImageSanitizer(@Value("${ltz.content.image.concurrency:" + DEFAULT_CONCURRENCY + "}") int concurrency) {
		this(concurrency, TimeUnit.SECONDS.toMillis(BUSY_WAIT_SECONDS));
	}

	/** Testlerde bekleme süresini kısaltmak için. */
	ImageSanitizer(int concurrency, long busyWaitMillis) {
		this.slots = new Semaphore(concurrency);
		this.busyWaitMillis = busyWaitMillis;
	}

	/** Varsayılan eşzamanlılıkla (testler için). */
	ImageSanitizer() {
		this(DEFAULT_CONCURRENCY, TimeUnit.SECONDS.toMillis(BUSY_WAIT_SECONDS));
	}

	/**
	 * Yüklemeyi doğrulayıp yeniden kodlar. Boyut, bir işleme yuvası alınmadan <b>önce</b> denetlenir; böylece büyük ya da
	 * boş dosya sınırlı yuvaları meşgul etmez. Çözme sırasında oluşan her beklenmeyen hata {@code CORRUPT} sayılır.
	 *
	 * @throws InvalidImageException boş, çok büyük, desteklenmeyen türde, bozuk ya da ölçüleri aşan görselde
	 * @throws ImageProcessingBusyException bütün işleme yuvaları dolu kalırsa (503)
	 */
	public SanitizedImage sanitize(byte[] upload) {
		if (upload == null || upload.length == 0) {
			throw new InvalidImageException(ImageRejectionReason.EMPTY);
		}
		if (upload.length > ContentImage.MAX_SIZE_BYTES) {
			throw new InvalidImageException(ImageRejectionReason.TOO_LARGE);
		}
		acquireSlot();
		try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(upload))) {
			return reencode(input, upload);
		} catch (IOException | RuntimeException exception) {
			throw exception instanceof InvalidImageException invalid
					? invalid
					: new InvalidImageException(ImageRejectionReason.CORRUPT, exception);
		} finally {
			// Yuva her durumda geri verilir; sızarsa bütün yüklemeler kalıcı olarak 503 almaya başlar.
			slots.release();
		}
	}

	/** Yuva alır; süre dolarsa ya da iş parçacığı kesilirse 503 olarak reddeder (kesinti işareti korunur). */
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

	/**
	 * Görseli çözüp yeniden kodlar. Ölçüler piksel verisi çözülmeden başlıktan okunur ve sınırlar o zaman denetlenir; bu
	 * sayede çok büyük ölçülü ("decompression bomb") bir dosya belleğe açılmadan reddedilir.
	 */
	private SanitizedImage reencode(ImageInputStream input, byte[] upload) throws IOException {
		ImageReader reader = pickReader(input);
		try {
			reader.setInput(input, true, true);
			int width = reader.getWidth(0);
			int height = reader.getHeight(0);
			if (width <= 0 || height <= 0 || width > ContentImage.MAX_SIDE_PIXELS || height > ContentImage.MAX_SIDE_PIXELS
					|| (long) width * height > ContentImage.MAX_PIXELS) {
				throw new InvalidImageException(ImageRejectionReason.DIMENSIONS_EXCEEDED);
			}
			boolean png = "png".equalsIgnoreCase(reader.getFormatName());
			// EXIF yönü yalnız JPEG'de vardır; yeniden kodlama EXIF'i attığından yön önce piksellere uygulanır.
			BufferedImage decoded = png ? reader.read(0)
					: ExifOrientation.apply(reader.read(0), ExifOrientation.read(upload));
			byte[] encoded = png ? encodePng(decoded) : encodeJpeg(decoded);
			// Yeniden kodlanmış çıktı da sınıra tabidir: kodlama bazı görsellerde dosyayı büyütebilir.
			if (encoded.length > ContentImage.MAX_SIZE_BYTES) {
				throw new InvalidImageException(ImageRejectionReason.TOO_LARGE);
			}
			return new SanitizedImage(encoded, png ? "image/png" : "image/jpeg", decoded.getWidth(), decoded.getHeight());
		} finally {
			reader.dispose();
		}
	}

	/** Baytların gerçek biçimine uyan JPEG ya da PNG okuyucusunu seçer; başka her biçim reddedilir. */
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
		throw new InvalidImageException(ImageRejectionReason.UNSUPPORTED_TYPE);
	}

	private byte[] encodePng(BufferedImage image) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		if (!ImageIO.write(image, "png", out)) {
			throw new InvalidImageException(ImageRejectionReason.CORRUPT);
		}
		return out.toByteArray();
	}

	/**
	 * JPEG saydamlık taşımaz: görsel RGB'ye (saydam alanlar beyaza boyanarak) çevrilir; JPEG yazıcısı alfa kanallı
	 * görseli yazamaz.
	 */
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
			throw new InvalidImageException(ImageRejectionReason.CORRUPT);
		}
		return out.toByteArray();
	}
}
