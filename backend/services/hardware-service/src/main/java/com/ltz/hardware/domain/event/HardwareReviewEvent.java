package com.ltz.hardware.domain.event;

import com.ltz.hardware.domain.entity.HardwareReview;
import com.ltz.hardware.domain.enums.HardwareReviewReportReason;
import com.ltz.hardware.domain.enums.HardwareReviewStatus;
import java.time.Instant;
import java.util.UUID;

/**
 * Yorum şikâyeti ve moderasyonu için outbox'a yazılan olay zarfı. Yerel v1 taslağıdır; gerçek
 * bir tüketici teslim sözleşmesi ima etmez.
 */
public record HardwareReviewEvent<T>(UUID eventId, String eventType, int eventVersion,
        Instant occurredAt, String producer, UUID aggregateId, T payload) {
    /** Olayı üreten servisin adı; tüketici tarafında kaynak ayrımı için zarfa yazılır. */
    private static final String SERVICE_NAME = "hardware-service";
    /** Zarf şema sürümü; payload alanları uyumsuz değiştiğinde artırılır. */
    private static final int EVENT_VERSION = 1;

    /** {@code ContentReported} olayının yükü: şikâyet edilen yorum ve şikâyet nedeni. */
    public record Reported(UUID reportId, UUID reviewId, UUID productId, HardwareReviewReportReason reason) { }

    /** {@code HardwareReviewModerated} olayının yükü: yorum sahibi ve moderasyon sonrası durum. */
    public record Moderated(UUID ownerId, UUID reviewId, HardwareReviewStatus status) { }

    /** Yorum şikâyet edildiğinde üretilir (olay tipi {@code ContentReported}). */
    public static HardwareReviewEvent<Reported> reported(HardwareReview review, UUID reportId, HardwareReviewReportReason reason) {
        return new HardwareReviewEvent<>(UUID.randomUUID(), "ContentReported", EVENT_VERSION, Instant.now(), SERVICE_NAME,
                review.getId(),
                new Reported(reportId, review.getId(), review.getProductId(), reason));
    }
    /** Yorumun görünürlüğü moderatörce değiştiğinde üretilir (olay tipi {@code HardwareReviewModerated}). */
    public static HardwareReviewEvent<Moderated> moderated(HardwareReview review) {
        return new HardwareReviewEvent<>(UUID.randomUUID(), "HardwareReviewModerated", EVENT_VERSION, Instant.now(), SERVICE_NAME,
                review.getId(),
                new Moderated(review.getUserId(), review.getId(), review.getStatus()));
    }
}
