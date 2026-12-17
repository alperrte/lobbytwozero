package com.ltz.hardware.application.service;

import com.ltz.hardware.domain.enums.HardwareInvalidImageReason;
import com.ltz.hardware.domain.exception.HardwareInvalidImageException;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Iterator;
import java.util.Objects;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;

/**
 * Kampanya görselini sunucuda doğrular: dosya adı/Content-Type yerine içeriğin gerçek biçimine (magic byte) bakar,
 * yalnız JPEG/PNG kabul eder (SVG ve aktif içerik reddedilir), boyut/piksel sınırını çözmeden önce uygular ve
 * görseli yeniden kodlar; böylece EXIF/konum, gömülü metadata ve polyglot yükler atılır.
 */
@Component
public class DealImageSanitizer {
    public static final int MAX_SIDE_PIXELS = 6000;
    public static final int MAX_PIXELS = 12_000_000;

    private final int maxBytes;

    /**
     * Dosya sınırının tek kaynağı {@code spring.servlet.multipart.max-file-size} değeridir; multipart
     * ayrıştırıcısı, istek filtresi ve bu sınıf aynı değeri kullanır. Sınırsız ({@code -1}) kabul edilmez.
     */
    public DealImageSanitizer(@Value("${spring.servlet.multipart.max-file-size}") DataSize maxFileSize) {
        long bytes = maxFileSize.toBytes();
        if (bytes <= 0 || bytes > Integer.MAX_VALUE) throw new IllegalStateException("Görsel boyut sınırı geçersiz");
        this.maxBytes = (int) bytes;
    }

    /** Kabul edilen en büyük görsel boyutu (bayt); yüklenen ve yeniden kodlanan içerik için geçerlidir. */
    public int maxBytes() { return maxBytes; }

    public record SanitizedImage(byte[] content, String mimeType, int width, int height) {
        @Override
        public boolean equals(Object other) {
            return other instanceof SanitizedImage(byte[] otherContent, String otherType, int otherWidth, int otherHeight)
                    && Arrays.equals(content, otherContent) && Objects.equals(mimeType, otherType) && width == otherWidth
                    && height == otherHeight;
        }

        @Override
        public int hashCode() {
            return Objects.hash(Arrays.hashCode(content), mimeType, width, height);
        }

        @Override
        public String toString() {
            return "SanitizedImage[content=" + content.length + " bytes, mimeType=" + mimeType + ", width=" + width
                    + ", height=" + height + "]";
        }
    }

    public SanitizedImage sanitize(byte[] upload) {
        if (upload == null || upload.length == 0) throw new HardwareInvalidImageException(HardwareInvalidImageReason.EMPTY);
        if (upload.length > maxBytes) throw new HardwareInvalidImageException(HardwareInvalidImageReason.TOO_LARGE);
        try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(upload))) {
            ImageReader reader = pickReader(input);
            try {
                return readAndEncode(input, reader);
            } finally {
                reader.dispose();
            }
        } catch (HardwareInvalidImageException exception) {
            throw exception;
        } catch (IOException | RuntimeException exception) {
            throw new HardwareInvalidImageException(HardwareInvalidImageReason.CORRUPT, exception);
        }
    }

    private SanitizedImage readAndEncode(ImageInputStream input, ImageReader reader) throws IOException {
        reader.setInput(input, true, true);
        int width = reader.getWidth(0);
        int height = reader.getHeight(0);
        validateDimensions(width, height);
        boolean png = "png".equalsIgnoreCase(reader.getFormatName());
        BufferedImage decoded = reader.read(0);
        byte[] encoded = png ? encodePng(decoded) : encodeJpeg(decoded);
        if (encoded.length > maxBytes) throw new HardwareInvalidImageException(HardwareInvalidImageReason.TOO_LARGE);
        return new SanitizedImage(encoded, png ? "image/png" : "image/jpeg", width, height);
    }

    private static void validateDimensions(int width, int height) {
        if (width <= 0 || height <= 0 || width > MAX_SIDE_PIXELS || height > MAX_SIDE_PIXELS
                || (long) width * height > MAX_PIXELS) {
            throw new HardwareInvalidImageException(HardwareInvalidImageReason.DIMENSIONS_EXCEEDED);
        }
    }

    private static ImageReader pickReader(ImageInputStream input) throws IOException {
        Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
        while (readers.hasNext()) {
            ImageReader reader = readers.next();
            String format = reader.getFormatName();
            if ("jpeg".equalsIgnoreCase(format) || "png".equalsIgnoreCase(format)) return reader;
            reader.dispose();
        }
        throw new HardwareInvalidImageException(HardwareInvalidImageReason.UNSUPPORTED_TYPE);
    }

    private static byte[] encodePng(BufferedImage image) throws IOException {
        var out = new ByteArrayOutputStream();
        if (!ImageIO.write(image, "png", out)) throw new HardwareInvalidImageException(HardwareInvalidImageReason.CORRUPT);
        return out.toByteArray();
    }

    private static byte[] encodeJpeg(BufferedImage image) throws IOException {
        BufferedImage rgb = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = rgb.createGraphics();
        try {
            graphics.drawImage(image, 0, 0, Color.WHITE, null);
        } finally {
            graphics.dispose();
        }
        var out = new ByteArrayOutputStream();
        if (!ImageIO.write(rgb, "jpeg", out)) throw new HardwareInvalidImageException(HardwareInvalidImageReason.CORRUPT);
        return out.toByteArray();
    }
}
