package com.ltz.hardware.application.service;

import com.ltz.hardware.application.port.DealLinkSource;
import com.ltz.hardware.domain.enums.DealLinkPreviewStatus;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareReviewWriteRepository;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HardwareDealLinkPreviewServiceTest {
    private static final String URL = "https://www.itopya.com/urun";

    private static final class Source implements DealLinkSource {
        private final boolean supported;
        private final String html;
        private final byte[] image;
        private URI requestedImage;

        Source(boolean supported, String html, byte[] image) {
            this.supported = supported;
            this.html = html;
            this.image = image;
        }

        @Override public boolean supportsPage(URI uri) { return supported; }

        @Override public Optional<Page> page(URI uri) {
            return Optional.ofNullable(html).map(text -> new Page(text.getBytes(StandardCharsets.UTF_8), "text/html"));
        }

        @Override public Optional<byte[]> image(URI uri) {
            requestedImage = uri;
            return Optional.ofNullable(image);
        }
    }

    private static HardwareDealLinkPreviewService service(DealLinkSource source) {
        var writes = new HardwareReviewWriteRepository(null) {
            @Override public void limit(UUID actorId, String peer, boolean moderator) {
                // Hız sınırı bu testin konusu değil; ön izleme akışı sınırsız çalışır.
            }
        };
        return new HardwareDealLinkPreviewService(source, new DealImageSanitizer(DataSize.ofMegabytes(2)), writes, UUID::randomUUID);
    }

    @Test
    void fillsSuggestionAndResolvesRelativeImage() throws Exception {
        var source = new Source(true, "<meta property='og:title' content='Ekran kartı'><meta property='og:image' content='/a.png'>",
                DealImageSanitizerTest.image("png", 4, 4));
        var result = service(source).preview(URL, "peer");
        assertThat(result.status()).isEqualTo(DealLinkPreviewStatus.OK);
        assertThat(result.title()).isEqualTo("Ekran kartı");
        assertThat(result.image().mimeType()).isEqualTo("image/png");
        assertThat(source.requestedImage).isEqualTo(URI.create("https://www.itopya.com/a.png"));
    }

    @Test
    void invalidImageIsDroppedButTextStays() {
        var html = "<title>Başlık</title><meta property='og:image' content='%s'>";
        for (var address : new String[] {"/a.webp", "ht tp://bozuk"}) {
            var result = service(new Source(true, html.formatted(address), "GIF89a".getBytes(StandardCharsets.US_ASCII)))
                    .preview(URL, "peer");
            assertThat(result.status()).isEqualTo(DealLinkPreviewStatus.OK);
            assertThat(result.image()).isNull();
        }
        assertThat(service(new Source(true, html.formatted("/a.png"), null)).preview(URL, "peer").image()).isNull();
    }

    @Test
    void reportsUnsupportedAndUnavailableWithoutContent() {
        assertThat(service(new Source(false, "<title>x</title>", null)).preview(URL, "peer").status())
                .isEqualTo(DealLinkPreviewStatus.UNSUPPORTED_HOST);
        assertThat(service(new Source(true, null, null)).preview(URL, "peer").status()).isEqualTo(DealLinkPreviewStatus.UNAVAILABLE);
        assertThat(service(new Source(true, "<p>boş</p>", null)).preview(URL, "peer").status()).isEqualTo(DealLinkPreviewStatus.UNAVAILABLE);
    }

    @Test
    void invalidLinksAreRejectedBeforeAnyRequest() {
        var service = service(new Source(true, "", null));
        for (var url : new String[] {"http://itopya.com", "https://127.0.0.1/", "https://localhost/", "javascript:alert(1)"}) {
            assertThatThrownBy(() -> service.preview(url, "peer"))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
