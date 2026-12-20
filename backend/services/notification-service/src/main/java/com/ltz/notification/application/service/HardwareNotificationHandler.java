package com.ltz.notification.application.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.notification.domain.enums.HardwareRemovalType;
import com.ltz.notification.domain.enums.IngestOutcome;
import com.ltz.notification.domain.exception.NotificationErrorCode;
import com.ltz.notification.domain.exception.NotificationException;
import com.ltz.notification.infrastructure.persistence.repository.NotificationRepository;
import com.ltz.notification.infrastructure.persistence.repository.NotificationRepository.HardwareDetails;
import com.ltz.notification.infrastructure.persistence.repository.NotificationRepository.Origin;

import lombok.RequiredArgsConstructor;

/**
 * Donanım olayları (hardware-service), v1: {@code ContentRemoved} moderasyonla kaldırılan incelemenin ya da indirim
 * gönderisinin sahibine bildirim üretir. İnceleme bildirimi ürüne, gönderi bildirimi indirim listesine işaret eder.
 * İşlemi yapan moderatör saklanmaz. Yük inbox kaydından önce doğrulanır; olay {@code eventId} ile bir kez uygulanır.
 */
@Service
@RequiredArgsConstructor
public class HardwareNotificationHandler {

    public static final String PRODUCER = "hardware-service";
    public static final String CONTENT_REMOVED = "ContentRemoved";

    private static final int MAX_LABEL_LENGTH = 320;
    private static final int UUID_LENGTH = 36;

    private final NotificationRepository notifications;
    private final Clock clock;

    @Transactional
    public IngestOutcome handle(UUID eventId, String eventType, Map<String, Object> payload) {
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        HardwareRemovalType removal = HardwareRemovalType.of(payload.get("targetType"))
                .orElseThrow(HardwareNotificationHandler::invalid);
        UUID content = uuid(payload.get("targetId"));
        UUID owner = uuid(payload.get("ownerId"));
        Target target = switch (removal) {
            case HARDWARE_REVIEW -> new Target(uuid(payload.get("productId")),
                    new HardwareDetails(label(payload.get("productName")), null));
            case DEAL_POST -> new Target(content, new HardwareDetails(null, label(payload.get("dealTitle"))));
        };

        notifications.lockForIngest();
        if (!notifications.rememberEvent(eventId, eventType, PRODUCER, now)) {
            return IngestOutcome.DUPLICATE;
        }
        notifications.addHardwareRemoval(new Origin(owner, null, eventId, now), removal, target.id(),
                target.details());
        return IngestOutcome.PROCESSED;
    }

    private static String label(Object value) {
        if (value instanceof String text && !text.isBlank() && text.length() <= MAX_LABEL_LENGTH) {
            return text;
        }
        throw invalid();
    }

    private static UUID uuid(Object value) {
        if (value instanceof String text && text.length() == UUID_LENGTH) {
            try {
                return UUID.fromString(text);
            } catch (IllegalArgumentException exception) {
                throw new NotificationException(NotificationErrorCode.INVALID_EVENT, exception);
            }
        }
        throw invalid();
    }

    private static NotificationException invalid() {
        return new NotificationException(NotificationErrorCode.INVALID_EVENT);
    }

    private record Target(UUID id, HardwareDetails details) {
    }
}
