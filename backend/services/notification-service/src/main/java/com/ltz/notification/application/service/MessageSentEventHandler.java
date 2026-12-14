package com.ltz.notification.application.service;

import java.time.Clock;
import java.time.Instant;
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

import lombok.RequiredArgsConstructor;

/**
 * {@code MessageSent} v1 (messaging-service): her alıcıya sohbet başına bir okunmamış bildirim. Sessize alan ve
 * engellenen kullanıcıları üretici {@code recipientIds}'ten çıkarır. Olay en az bir kez gelir; {@code eventId} ile bir
 * kez uygulanır.
 */
@Service
@RequiredArgsConstructor
public class MessageSentEventHandler {

    /** Grup üst sınırıyla (messaging) aynı. */
    private static final int MAX_RECIPIENTS = 100;
    private static final Set<String> CONVERSATION_TYPES = Set.of("DIRECT", "GROUP");

    private final NotificationRepository notifications;
    private final Clock clock;

    @Transactional
    public void handle(UUID eventId, UUID conversationId, Map<String, Object> payload) {
        UUID sender = uuid(payload.get("senderId"));
        if (!conversationId.equals(uuid(payload.get("conversationId")))) {
            throw invalid();
        }
        String type = conversationType(payload.get("conversationType"));
        List<UUID> recipients = recipients(payload.get("recipientIds"));

        notifications.lockForIngest();
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        if (!notifications.rememberEvent(eventId, "MessageSent", "messaging-service", now) || notifications.isErased(sender)) {
            return;
        }
        recipients.stream()
                .filter(recipient -> !recipient.equals(sender))
                .forEach(recipient -> notifications.addMessage(recipient, conversationId, type, sender,
                        eventId, now));
    }

    private static String conversationType(Object value) {
        if (value instanceof String type && CONVERSATION_TYPES.contains(type)) {
            return type;
        }
        throw invalid();
    }

    /** Sıralı ve tekil: eşzamanlı olaylar satırları aynı sırayla kilitler (deadlock olmaz). */
    private static List<UUID> recipients(Object value) {
        if (!(value instanceof List<?> list) || list.size() > MAX_RECIPIENTS) {
            throw invalid();
        }
        return list.stream().map(MessageSentEventHandler::uuid).distinct().sorted().toList();
    }

    private static UUID uuid(Object value) {
        if (value instanceof String text) {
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
}
