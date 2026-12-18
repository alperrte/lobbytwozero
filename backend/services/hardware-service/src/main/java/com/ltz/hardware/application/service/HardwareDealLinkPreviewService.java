package com.ltz.hardware.application.service;

import com.ltz.hardware.api.dto.response.DealLinkPreviewResponse;
import com.ltz.hardware.api.dto.response.DealLinkPreviewResponse.PreviewImage;
import com.ltz.hardware.application.port.CurrentActor;
import com.ltz.hardware.application.port.DealLinkSource;
import com.ltz.hardware.domain.entity.DealUrl;
import com.ltz.hardware.domain.enums.DealLinkPreviewStatus;
import com.ltz.hardware.domain.exception.HardwareInvalidImageException;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareReviewWriteRepository;
import java.net.URI;
import java.util.Base64;
import org.springframework.stereotype.Service;

/** Paylaşım formu için OpenGraph önerisi. Hiçbir şey saklamaz; dış istek sırasında DB transaction'ı açık değildir. */
@Service
public class HardwareDealLinkPreviewService {
    private final DealLinkSource source;
    private final DealImageSanitizer sanitizer;
    private final HardwareReviewWriteRepository writes;
    private final CurrentActor actor;

    public HardwareDealLinkPreviewService(DealLinkSource source, DealImageSanitizer sanitizer,
            HardwareReviewWriteRepository writes, CurrentActor actor) {
        this.source = source;
        this.sanitizer = sanitizer;
        this.writes = writes;
        this.actor = actor;
    }

    /**
     * URL'yi temizleyip hız sınırını uygular, ardından sayfa meta verisinden öneri üretir. İzinli olmayan ana makine
     * {@code UNSUPPORTED_HOST}, sayfa alınamaz veya hiç meta yoksa {@code UNAVAILABLE} döner. Bilerek {@code @Transactional}
     * değildir: dış HTTP çağrısı sırasında veritabanı bağlantısı tutulmaz.
     */
    public DealLinkPreviewResponse preview(String url, String peer) {
        var viewer = actor.requireUserId();
        var uri = URI.create(DealUrl.clean(url));
        writes.limit(viewer, peer, false);
        if (!source.supportsPage(uri)) return DealLinkPreviewResponse.empty(DealLinkPreviewStatus.UNSUPPORTED_HOST);
        var page = source.page(uri);
        if (page.isEmpty()) return DealLinkPreviewResponse.empty(DealLinkPreviewStatus.UNAVAILABLE);
        var meta = DealLinkMetaParser.parse(page.get());
        if (meta.title() == null && meta.description() == null && meta.image() == null) {
            return DealLinkPreviewResponse.empty(DealLinkPreviewStatus.UNAVAILABLE);
        }
        return new DealLinkPreviewResponse(DealLinkPreviewStatus.OK, meta.title(), meta.description(), image(uri, meta.image()));
    }

    /** Görsel önerisi isteğe bağlıdır: okunamayan, büyük veya JPEG/PNG olmayan görsel sessizce atlanır. */
    private PreviewImage image(URI page, String address) {
        if (address == null) return null;
        try {
            var bytes = source.image(page.resolve(address));
            if (bytes.isEmpty()) return null;
            var safe = sanitizer.sanitize(bytes.get());
            return new PreviewImage(safe.mimeType(), Base64.getEncoder().encodeToString(safe.content()));
        } catch (IllegalArgumentException | HardwareInvalidImageException _) {
            return null;
        }
    }
}
