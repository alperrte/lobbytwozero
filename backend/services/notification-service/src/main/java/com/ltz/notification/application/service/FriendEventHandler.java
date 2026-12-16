package com.ltz.notification.application.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.notification.domain.exception.NotificationErrorCode;
import com.ltz.notification.domain.exception.NotificationException;
import com.ltz.notification.infrastructure.persistence.repository.NotificationRepository;

import lombok.RequiredArgsConstructor;

/**
 * Arkadaşlık olayları (social-service, SOC-13): {@code FriendRequestSent} v1 alıcıya, {@code FriendRequestAccepted} v1
 * isteği gönderene bildirilir. Kabul, alıcıdaki "istek geldi" bildirimini de kapatır. Engelli çiftler için social
 * istek oluşturmaz. Olay en az bir kez gelir; {@code eventId} ile bir kez uygulanır.
 */
@Service
@RequiredArgsConstructor
public class FriendEventHandler {

    public static final String REQUEST_SENT = "FriendRequestSent";
    public static final String REQUEST_ACCEPTED = "FriendRequestAccepted";

    private final NotificationRepository notifications;
    private final Clock clock;

    @Transactional
    public void handle(UUID eventId, String eventType, Map<String, Object> payload) {
        UUID sender = uuid(payload.get("senderId"));
        UUID receiver = uuid(payload.get("receiverId"));
        notifications.lockForIngest();
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        if (!notifications.rememberEvent(eventId, eventType, "social-service", now)) {
            return;
        }
        boolean accepted = REQUEST_ACCEPTED.equals(eventType);
        if (accepted) {
            notifications.markFriendRequestRead(receiver, sender, now);
        }
        UUID recipient = accepted ? sender : receiver;
        UUID actor = accepted ? receiver : sender;
        if (!notifications.isErased(actor)) {
            notifications.addFriend(recipient, accepted, actor, eventId, now);
        }
    }

    private static UUID uuid(Object value) {
        if (value instanceof String text) {
            try {
                return UUID.fromString(text);
            } catch (IllegalArgumentException exception) {
                throw new NotificationException(NotificationErrorCode.INVALID_EVENT, exception);
            }
        }
        throw new NotificationException(NotificationErrorCode.INVALID_EVENT);
    }
}
