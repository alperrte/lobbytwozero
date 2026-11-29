package com.ltz.hardware.application.port;

import java.net.URI;
import java.util.Optional;

/** Allowlist'teki mağaza sayfalarını sınırlı ve yönlendirmesiz okur; başarısızlık boş sonuçtur. */
public interface DealLinkSource {
    boolean supportsPage(URI uri);

    Optional<Page> page(URI uri);

    /** Görsel ana makinesi de allowlist ve iç adres denetiminden geçer. */
    Optional<byte[]> image(URI uri);

    record Page(byte[] body, String contentType) { }
}
