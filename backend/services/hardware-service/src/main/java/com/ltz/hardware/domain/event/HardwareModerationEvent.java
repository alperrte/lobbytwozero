package com.ltz.hardware.domain.event;

import com.ltz.hardware.domain.enums.HardwareModerationAction;
import com.ltz.hardware.domain.enums.HardwareModerationEventType;
import com.ltz.hardware.domain.enums.HardwareModerationTargetType;
import com.ltz.hardware.domain.enums.HardwareReviewModerationAction;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Outbox'a yazılan ve {@code /internal/events} uçlarına gönderilen olay zarfı. Olay kimliği kaynağından
 * (rapor veya karar) deterministik türetilir; aynı kaynak iki kez yazılsa da alıcıda tek olay olur.
 */
public record HardwareModerationEvent<T extends HardwareModerationPayload>(UUID eventId, String eventType,
        int eventVersion, Instant occurredAt, String producer, UUID aggregateId, T payload) {
    /** Olayı üreten servisin adı; tüketici tarafında kaynak ayrımı için zarfa yazılır. */
    private static final String SERVICE_NAME = "hardware-service";
    /** Zarf şema sürümü; payload alanları uyumsuz değiştiğinde artırılır. */
    private static final int EVENT_VERSION = 1;
    /** Moderasyon kararlarını üreten tek servis. */
    public static final String ADMIN_PRODUCER = "admin-service";

    /** Yönetim servisinden gelen {@code ModerationActionTaken} yükü. */
    public record ActionTaken(HardwareModerationTargetType targetType, UUID targetId, HardwareModerationAction action,
            Instant decidedAt) implements HardwareModerationPayload {
        public ActionTaken {
            Objects.requireNonNull(targetType);
            Objects.requireNonNull(targetId);
            Objects.requireNonNull(action);
            Objects.requireNonNull(decidedAt);
        }
    }

    /** {@code ContentReported} yükü (yönetim servisine). */
    public record Reported(UUID reportId, HardwareModerationTargetType targetType, UUID targetId,
            UUID targetAuthorId, UUID reporterId, String reason, String detail, Instant reportedAt)
            implements HardwareModerationPayload { }

    /** Kaldırılan inceleme için {@code ContentRemoved} yükü (Notification'a); raporlayan ve yönetici kimliği yoktur. */
    public record ReviewRemoved(HardwareModerationTargetType targetType, UUID targetId, UUID ownerId,
            UUID productId, String productName) implements HardwareModerationPayload { }

    /** Kaldırılan kampanya gönderisi için {@code ContentRemoved} yükü (Notification'a). */
    public record DealRemoved(HardwareModerationTargetType targetType, UUID targetId, UUID ownerId,
            String dealTitle) implements HardwareModerationPayload { }

    /** {@code ModerationDecisionApplied} yükü: karar Hardware'ın kendi moderasyon ucundan uygulanmıştır. */
    public record DecisionApplied(HardwareModerationTargetType targetType, UUID targetId,
            HardwareReviewModerationAction action, Instant decidedAt) implements HardwareModerationPayload { }

    /** Raporun {@code ContentReported} olay kimliği. */
    public static UUID reportedEventId(UUID reportId) {
        return deterministicId(HardwareModerationEventType.CONTENT_REPORTED, reportId);
    }

    /** Rapor olayı; olay zamanı rapor zamanıdır. */
    public static HardwareModerationEvent<Reported> reported(Reported payload) {
        return of(reportedEventId(payload.reportId()), HardwareModerationEventType.CONTENT_REPORTED,
                payload.reportedAt(), payload);
    }

    /** İçerik kaldırma olayı; {@code decisionId} kaldırmaya yol açan karardır. */
    public static <P extends HardwareModerationPayload> HardwareModerationEvent<P> removed(UUID decisionId, P payload) {
        return of(deterministicId(HardwareModerationEventType.CONTENT_REMOVED, decisionId),
                HardwareModerationEventType.CONTENT_REMOVED, Instant.now(), payload);
    }

    /** Doğrudan uçtan uygulanan kararın yönetim servisine bildirimi. */
    public static HardwareModerationEvent<DecisionApplied> decisionApplied(UUID decisionId, DecisionApplied payload) {
        return of(deterministicId(HardwareModerationEventType.DECISION_APPLIED, decisionId),
                HardwareModerationEventType.DECISION_APPLIED, payload.decidedAt(), payload);
    }

    private static UUID deterministicId(HardwareModerationEventType type, UUID sourceId) {
        return UUID.nameUUIDFromBytes((type.wireName() + ":" + sourceId).getBytes(StandardCharsets.UTF_8));
    }

    private static <P extends HardwareModerationPayload> HardwareModerationEvent<P> of(UUID eventId,
            HardwareModerationEventType type, Instant occurredAt, P payload) {
        return new HardwareModerationEvent<>(eventId, type.wireName(), EVENT_VERSION, occurredAt, SERVICE_NAME,
                payload.targetId(), payload);
    }
}
