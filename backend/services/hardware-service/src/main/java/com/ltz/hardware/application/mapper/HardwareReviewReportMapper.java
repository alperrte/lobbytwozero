package com.ltz.hardware.application.mapper;

import com.ltz.hardware.api.dto.response.HardwareReviewReportResponse;
import com.ltz.hardware.domain.entity.HardwareReviewReport;
import java.util.Map;
import java.util.UUID;

/**
 * Yorum raporunu yanıta çevirir. Durum boşsa NOT_AVAILABLE; outbox PENDING ise teslim durumu NOT_DELIVERED,
 * aksi halde NOT_VERIFIED döner (teslim ayrıca doğrulanmaz).
 */
public final class HardwareReviewReportMapper {
    /** Outbox olayı henüz işlenmemiş (bekliyor) durumu. */
    public static final String PENDING = "PENDING";
    /** Olay teslim edilmedi; moderasyon ve rapor yanıtlarında ortak değerdir. */
    public static final String NOT_DELIVERED = "NOT_DELIVERED";
    private static final String NOT_AVAILABLE = "NOT_AVAILABLE";
    private static final String NOT_VERIFIED = "NOT_VERIFIED";

    private HardwareReviewReportMapper() { }

    /** Raporun outbox olay durumunu toplu sorgu sonucundan bulup yanıtı üretir; olay kimliği yoksa durum bilinmez. */
    public static HardwareReviewReportResponse fromStatuses(HardwareReviewReport report, Map<UUID, String> statuses) {
        return toResponse(report, report.getOutboxEventId() == null ? null : statuses.get(report.getOutboxEventId()));
    }

    /** Yanıtı üretir; durum boşsa {@code NOT_AVAILABLE}, yalnız PENDING durumunda teslim {@code NOT_DELIVERED}, aksi halde doğrulanmamıştır. */
    public static HardwareReviewReportResponse toResponse(HardwareReviewReport report, String status) {
        return new HardwareReviewReportResponse(report.getId(), report.getReviewId(), report.getReason(), report.getDetails(),
                report.getCreatedAt(), status == null ? NOT_AVAILABLE : status,
                PENDING.equals(status) ? NOT_DELIVERED : NOT_VERIFIED);
    }
}
