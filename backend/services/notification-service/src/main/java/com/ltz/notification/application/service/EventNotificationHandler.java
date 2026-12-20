package com.ltz.notification.application.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.notification.domain.exception.NotificationErrorCode;
import com.ltz.notification.domain.exception.NotificationException;
import com.ltz.notification.infrastructure.persistence.repository.NotificationRepository;
import com.ltz.notification.infrastructure.persistence.repository.NotificationRepository.EventDetails;
import com.ltz.notification.infrastructure.persistence.repository.NotificationRepository.EventNotice;

import lombok.RequiredArgsConstructor;

/**
 * Etkinlik olayları (event-service, docs/architecture.md §6.3), hepsi v1: {@code EventReminderDue} (NOT-EVT-01),
 * {@code EventCancelled} (NOT-EVT-02), {@code EventUpdated} (NOT-EVT-03). Alıcıları event-service belirler; işlemi
 * yapan kullanıcı ({@code actorId}) alıcılardan çıkarılır, başlamış etkinliğin hatırlatması üretilmez. Kalan süre teslim
 * anına göre hesaplanır; geç teslim edilen hatırlatma gerçek kalan süreyi gösterir. Yük, inbox kaydından önce
 * doğrulanır: geçersiz olay "işlendi" sayılmaz. Olay en az bir kez gelir; {@code eventId} ile bir kez uygulanır.
 */
@Service
@RequiredArgsConstructor
public class EventNotificationHandler {

    public static final String PRODUCER = "event-service";
    public static final String REMINDER_DUE = "EventReminderDue";
    public static final String CANCELLED = "EventCancelled";
    public static final String UPDATED = "EventUpdated";
    public static final Set<String> EVENT_TYPES = Set.of(REMINDER_DUE, CANCELLED, UPDATED);

    static final int MAX_RECIPIENTS = 500;
    static final int MAX_TITLE_LENGTH = 120;
    static final long REMINDER_WINDOW_MINUTES = 180;

    private static final String STARTS_AT = "startsAt";
    private static final String ENDS_AT = "endsAt";
    private static final Set<String> UPDATABLE_FIELDS = Set.of("title", "description", STARTS_AT, ENDS_AT, "game",
            "platforms", "capacity");
    private static final int UUID_LENGTH = 36;
    private static final int MAX_INSTANT_LENGTH = 40;

    private final NotificationRepository notifications;
    private final Clock clock;

    @Transactional
    public void handle(UUID eventId, String eventType, UUID aggregateId, Map<String, Object> payload) {
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        UUID target = uuid(payload.get("eventId"));
        if (!target.equals(aggregateId)) {
            throw invalid();
        }
        String title = title(payload.get("title"));
        List<UUID> recipients = recipients(payload.get("recipientIds"));
        Object actorValue = payload.get("actorId");
        UUID actor = actorValue == null ? null : uuid(actorValue);
        EventDetails details = details(eventType, payload, title, now);

        notifications.lockForIngest();
        if (!notifications.rememberEvent(eventId, eventType, PRODUCER, now)
                || (actor != null && notifications.isErased(actor))) {
            return;
        }
        if (REMINDER_DUE.equals(eventType) && !details.startsAt().isAfter(now)) {
            // Etkinlik başladı: hatırlatma artık anlamsız; olay işlenmiş sayılır, bildirim üretilmez.
            return;
        }
        String type = type(eventType);
        EventNotice notice = new EventNotice(type, titleKey(type), target, details);
        recipients.stream()
                .filter(recipient -> !recipient.equals(actor))
                .forEach(recipient -> notifications.addEvent(recipient, notice,
                        actor == null ? recipient : actor, eventId, now));
    }

    /** Kalan süre dakika olarak yukarı yuvarlanır ve 180 dakikayla sınırlanır (en az 1). */
    static int minutesUntil(Instant now, Instant startsAt) {
        long seconds = Math.max(0, Duration.between(now, startsAt).toSeconds());
        long minutes = (seconds + 59) / 60;
        return (int) Math.clamp(minutes, 1, REMINDER_WINDOW_MINUTES);
    }

    private static EventDetails details(String eventType, Map<String, Object> payload, String title, Instant now) {
        return switch (eventType) {
            case REMINDER_DUE -> {
                Instant startsAt = instant(payload.get(STARTS_AT));
                yield new EventDetails(title, startsAt, null, minutesUntil(now, startsAt), null);
            }
            case CANCELLED -> new EventDetails(title, null, null, null, null);
            case UPDATED -> {
                boolean scheduleChanged = changedFields(payload.get("changedFields")).stream()
                        .anyMatch(field -> STARTS_AT.equals(field) || ENDS_AT.equals(field));
                yield scheduleChanged
                        ? new EventDetails(title, instant(payload.get(STARTS_AT)), instant(payload.get(ENDS_AT)),
                                null, true)
                        : new EventDetails(title, null, null, null, false);
            }
            default -> throw new NotificationException(NotificationErrorCode.UNSUPPORTED_EVENT);
        };
    }

    private static String type(String eventType) {
        return switch (eventType) {
            case REMINDER_DUE -> "EVENT_REMINDER";
            case CANCELLED -> "EVENT_CANCELLED";
            default -> "EVENT_UPDATED";
        };
    }

    private static String titleKey(String type) {
        return switch (type) {
            case "EVENT_REMINDER" -> "notification.eventReminder";
            case "EVENT_CANCELLED" -> "notification.eventCancelled";
            default -> "notification.eventUpdated";
        };
    }

    /** Sıralı ve tekil: eşzamanlı olaylar satırları aynı sırayla kilitler (deadlock olmaz). */
    private static List<UUID> recipients(Object value) {
        if (!(value instanceof List<?> list) || list.isEmpty() || list.size() > MAX_RECIPIENTS) {
            throw invalid();
        }
        return list.stream().map(EventNotificationHandler::uuid).distinct().sorted().toList();
    }

    private static List<String> changedFields(Object value) {
        if (!(value instanceof List<?> list) || list.isEmpty() || list.size() > UPDATABLE_FIELDS.size()) {
            throw invalid();
        }
        return list.stream().map(item -> {
            if (!(item instanceof String field) || !UPDATABLE_FIELDS.contains(field)) {
                throw invalid();
            }
            return field;
        }).toList();
    }

    private static String title(Object value) {
        if (!(value instanceof String text) || text.isBlank() || text.length() > MAX_TITLE_LENGTH) {
            throw invalid();
        }
        return text.strip();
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

    private static Instant instant(Object value) {
        if (value instanceof String text && text.length() <= MAX_INSTANT_LENGTH) {
            try {
                return Instant.parse(text);
            } catch (DateTimeParseException exception) {
                throw new NotificationException(NotificationErrorCode.INVALID_EVENT, exception);
            }
        }
        throw invalid();
    }

    private static NotificationException invalid() {
        return new NotificationException(NotificationErrorCode.INVALID_EVENT);
    }
}
