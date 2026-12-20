package com.ltz.hardware.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ltz.hardware.domain.enums.HardwareInvalidImageReason;
import com.ltz.hardware.domain.exception.HardwareInvalidImageException;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;

public class DealImageSanitizerTest {
    private final DealImageSanitizer sanitizer = new DealImageSanitizer(DataSize.ofMegabytes(2));

    public static byte[] image(String format, int width, int height) throws IOException {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), format, out);
        return out.toByteArray();
    }

    @Test
    void reencodesPngAndJpegKeepingDimensions() throws IOException {
        var png = sanitizer.sanitize(image("png", 40, 20));
        assertThat(png.mimeType()).isEqualTo("image/png");
        assertThat(png.width()).isEqualTo(40);
        assertThat(png.height()).isEqualTo(20);
        var jpeg = sanitizer.sanitize(image("jpeg", 30, 30));
        assertThat(jpeg.mimeType()).isEqualTo("image/jpeg");
    }

    @Test
    void discardsTrailingPayloadAfterTheImage() throws IOException {
        var original = image("png", 10, 10);
        var payload = "<script/>".getBytes(StandardCharsets.UTF_8);
        var polyglot = new byte[original.length + payload.length];
        System.arraycopy(original, 0, polyglot, 0, original.length);
        System.arraycopy(payload, 0, polyglot, original.length, payload.length);
        var clean = sanitizer.sanitize(polyglot);
        assertThat(new String(clean.content(), StandardCharsets.ISO_8859_1)).doesNotContain("<script/>");
    }

    @Test
    void rejectsEmptySvgGifCorruptOversizeAndHugeDimensions() throws IOException {
        assertReason(new byte[0], HardwareInvalidImageReason.EMPTY);
        assertReason(null, HardwareInvalidImageReason.EMPTY);
        assertReason("<svg xmlns=\"http://www.w3.org/2000/svg\"/>".getBytes(StandardCharsets.UTF_8), HardwareInvalidImageReason.UNSUPPORTED_TYPE);
        assertReason(image("gif", 5, 5), HardwareInvalidImageReason.UNSUPPORTED_TYPE);
        assertReason(new byte[] {(byte) 0x89, 'P', 'N', 'G', 1, 2, 3}, HardwareInvalidImageReason.UNSUPPORTED_TYPE);
        assertReason(new byte[sanitizer.maxBytes() + 1], HardwareInvalidImageReason.TOO_LARGE);
        assertReason(image("png", DealImageSanitizer.MAX_SIDE_PIXELS + 1, 1), HardwareInvalidImageReason.DIMENSIONS_EXCEEDED);
    }

    @Test
    void sizeLimitComesFromConfiguredFileSizeAndMustBePositive() {
        assertThat(new DealImageSanitizer(DataSize.ofKilobytes(512)).maxBytes()).isEqualTo(512 * 1024);
        for (var invalid : new DataSize[] {DataSize.ofBytes(-1), DataSize.ofBytes(0), DataSize.ofGigabytes(4)}) {
            assertThatThrownBy(() -> new DealImageSanitizer(invalid)).isInstanceOf(IllegalStateException.class);
        }
    }

    @Test
    void preservesDecoderFailureForTruncatedPng() throws IOException {
        var truncated = Arrays.copyOf(image("png", 10, 10), 16);
        assertThatThrownBy(() -> sanitizer.sanitize(truncated))
                .isInstanceOfSatisfying(HardwareInvalidImageException.class, exception -> {
                    assertThat(exception.getReason()).isEqualTo(HardwareInvalidImageReason.CORRUPT);
                    assertThat(exception.getCause()).isInstanceOf(IOException.class);
                });
    }

    /** Eşzamanlı çözme sınırı: yer doluyken yeni görsel bekler, yer açılınca işlenir; hatalı görsel yeri tutmaz. */
    @Test
    void waitsForAFreeSlotAndReturnsItEvenWhenTheImageIsRejected() throws Exception {
        var upload = image("png", 8, 8);
        for (int i = 0; i <= DealImageSanitizer.MAX_CONCURRENT_IMAGES; i++) {
            assertReason(new byte[] {1, 2, 3}, HardwareInvalidImageReason.UNSUPPORTED_TYPE);
        }
        sanitizer.slots.acquire(DealImageSanitizer.MAX_CONCURRENT_IMAGES);
        var waiting = CompletableFuture.supplyAsync(() -> sanitizer.sanitize(upload));
        assertThatThrownBy(() -> waiting.get(200, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
        sanitizer.slots.release(DealImageSanitizer.MAX_CONCURRENT_IMAGES);
        assertThat(waiting.get(10, TimeUnit.SECONDS).width()).isEqualTo(8);
        assertThat(sanitizer.slots.availablePermits()).isEqualTo(DealImageSanitizer.MAX_CONCURRENT_IMAGES);
    }

    private void assertReason(byte[] upload, HardwareInvalidImageReason reason) {
        assertThatThrownBy(() -> sanitizer.sanitize(upload)).isInstanceOfSatisfying(HardwareInvalidImageException.class,
                e -> assertThat(e.getReason()).isEqualTo(reason));
    }
}
