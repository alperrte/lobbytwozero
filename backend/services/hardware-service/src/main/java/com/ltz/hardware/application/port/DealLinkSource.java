package com.ltz.hardware.application.port;

import java.net.URI;
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;

/** Allowlist'teki mağaza sayfalarını sınırlı ve yönlendirmesiz okur; başarısızlık boş sonuçtur. */
public interface DealLinkSource {
    boolean supportsPage(URI uri);

    Optional<Page> page(URI uri);

    /** Görsel ana makinesi de allowlist ve iç adres denetiminden geçer. */
    Optional<byte[]> image(URI uri);

    record Page(byte[] body, String contentType) {
        @Override
        public boolean equals(Object other) {
            return other instanceof Page(byte[] otherBody, String otherType) && Arrays.equals(body, otherBody)
                    && Objects.equals(contentType, otherType);
        }

        @Override
        public int hashCode() {
            return 31 * Arrays.hashCode(body) + Objects.hashCode(contentType);
        }

        @Override
        public String toString() {
            return "Page[body=" + (body == null ? 0 : body.length) + " bytes, contentType=" + contentType + "]";
        }
    }
}
