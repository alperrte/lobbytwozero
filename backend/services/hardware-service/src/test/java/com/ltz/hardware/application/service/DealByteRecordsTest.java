package com.ltz.hardware.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.ltz.hardware.api.dto.response.DealImageContent;
import com.ltz.hardware.application.port.DealLinkSource.Page;
import com.ltz.hardware.application.service.DealImageSanitizer.SanitizedImage;
import org.junit.jupiter.api.Test;

/** Bayt dizisi taşıyan kayıtlar eşitlik, özet ve metin üretiminde dizinin içeriğine bakar; referansına değil. */
class DealByteRecordsTest {

    private static final Object STRANGER = new Object();

    @Test
    void imageContentComparesByteContent() {
        var first = new DealImageContent(new byte[] {1, 2, 3}, "image/png");
        var same = new DealImageContent(new byte[] {1, 2, 3}, "image/png");

        assertThat(first).isEqualTo(same).hasSameHashCodeAs(same).isNotEqualTo(new DealImageContent(new byte[] {1, 2}, "image/png"))
                .isNotEqualTo(new DealImageContent(new byte[] {1, 2, 3}, "image/jpeg")).isNotEqualTo(STRANGER);
        assertThat(first.toString()).contains("3 bytes", "image/png").doesNotContain("[B@");
        assertThat(new DealImageContent(null, null).toString()).contains("0 bytes");
    }

    @Test
    void fetchedPageComparesByteContent() {
        var first = new Page(new byte[] {4, 5}, "text/html");
        var same = new Page(new byte[] {4, 5}, "text/html");

        assertThat(first).isEqualTo(same).hasSameHashCodeAs(same).isNotEqualTo(new Page(new byte[] {4}, "text/html"))
                .isNotEqualTo(new Page(new byte[] {4, 5}, "text/plain")).isNotEqualTo(STRANGER);
        assertThat(first.toString()).contains("2 bytes", "text/html").doesNotContain("[B@");
        assertThat(new Page(null, null).toString()).contains("0 bytes");
    }

    @Test
    void sanitizedImageComparesByteContentAndDimensions() {
        var first = new SanitizedImage(new byte[] {7, 8}, "image/png", 10, 20);
        var same = new SanitizedImage(new byte[] {7, 8}, "image/png", 10, 20);

        assertThat(first).isEqualTo(same).hasSameHashCodeAs(same).isNotEqualTo(new SanitizedImage(new byte[] {7}, "image/png", 10, 20))
                .isNotEqualTo(new SanitizedImage(new byte[] {7, 8}, "image/jpeg", 10, 20))
                .isNotEqualTo(new SanitizedImage(new byte[] {7, 8}, "image/png", 11, 20))
                .isNotEqualTo(new SanitizedImage(new byte[] {7, 8}, "image/png", 10, 21)).isNotEqualTo(STRANGER);
        assertThat(first.toString()).contains("2 bytes", "image/png", "width=10", "height=20").doesNotContain("[B@");
    }
}
