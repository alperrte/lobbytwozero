package com.ltz.hardware.application.mapper;

import com.ltz.hardware.api.dto.response.HardwareReviewModerationReportResponse;
import com.ltz.hardware.api.dto.response.HardwareReviewReportResponse;
import com.ltz.hardware.domain.entity.HardwareReviewReport;
import java.util.Map;
import java.util.UUID;

/**
 * Yorum raporunu yanıta çevirir. Teslim durumu eski sözleşmedeki anlamıyla hesaplanır: outbox durumu boşsa
 * NOT_AVAILABLE; PENDING ise teslim NOT_DELIVERED, aksi halde NOT_VERIFIED (teslim ayrıca doğrulanmaz).
 * HW-13 ile gelen UNROUTED durumu (alıcısı olmadığı için hiç gönderilmeyen olay) da NOT_DELIVERED sayılır.
 */
public final class HardwareReviewReportMapper {
    /** Outbox olayı henüz işlenmemiş (bekliyor) durumu. */
    public static final String PENDING = "PENDING";
    /** Olay teslim edilmedi; moderasyon ve rapor yanıtlarında ortak değerdir. */
    public static final String NOT_DELIVERED = "NOT_DELIVERED";
    private static final String NOT_AVAILABLE = "NOT_AVAILABLE";
    private static final String NOT_VERIFIED = "NOT_VERIFIED";
    /** Alıcısı olmadığı için gönderilmeyen olay (V203); teslim edilmemiş sayılır. */
    private static final String UNROUTED = "UNROUTED";

    private HardwareReviewReportMapper() { }

    /** Raporun outbox olay durumunu toplu sorgu sonucundan bulup yanıtı üretir; olay kimliği yoksa durum bilinmez. */
    public static HardwareReviewReportResponse fromStatuses(HardwareReviewReport report, Map<UUID, String> statuses) {
        return toResponse(report, statusOf(report, statuses));
    }

    /** Yanıtı üretir; durum boşsa {@code NOT_AVAILABLE}, yalnız PENDING/UNROUTED durumunda teslim {@code NOT_DELIVERED}, aksi halde doğrulanmamıştır. */
    public static HardwareReviewReportResponse toResponse(HardwareReviewReport report, String status) {
        return new HardwareReviewReportResponse(report.getId(), report.getReviewId(), report.getReason(), report.getDetails(),
                report.getCreatedAt(), outboxStatus(status), deliveryStatus(status));
    }

    /**
     * Moderatör görünümü: eski alanlar (reviewId, outboxStatus, deliveryStatus) aynı anlamla, raporlayan ve
     * rapor durumu ek olarak döner.
     */
    public static HardwareReviewModerationReportResponse toModerationReport(HardwareReviewReport report,
            Map<UUID, String> statuses) {
        var status = statusOf(report, statuses);
        return new HardwareReviewModerationReportResponse(report.getId(), report.getReviewId(), report.getReporterId(),
                report.getReason().name(), report.getDetails(), report.getStatus().name(), report.getCreatedAt(),
                outboxStatus(status), deliveryStatus(status));
    }

    private static String statusOf(HardwareReviewReport report, Map<UUID, String> statuses) {
        return report.getOutboxEventId() == null ? null : statuses.get(report.getOutboxEventId());
    }

    private static String outboxStatus(String status) {
        return status == null ? NOT_AVAILABLE : status;
    }

    private static String deliveryStatus(String status) {
        return PENDING.equals(status) || UNROUTED.equals(status) ? NOT_DELIVERED : NOT_VERIFIED;
    }
}
