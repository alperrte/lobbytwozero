package com.ltz.notification.api.controller;

import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.notification.api.dto.request.InboundEventRequest;
import com.ltz.notification.application.service.CommunityNotificationHandler;
import com.ltz.notification.application.service.EventNotificationHandler;
import com.ltz.notification.application.service.FriendEventHandler;
import com.ltz.notification.application.service.MessageSentEventHandler;
import com.ltz.notification.application.service.NewsNotificationHandler;
import com.ltz.notification.domain.exception.NotificationErrorCode;
import com.ltz.notification.domain.exception.NotificationException;
import com.ltz.notification.infrastructure.security.TokenClaims;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Servisler arası olay girişi (Gateway'e açık değil). Token'ın çağıranı zarftaki {@code producer} ile aynı olmalıdır.
 * Desteklenmeyen olay 422 döner: kabul edilmiş sayılmaz, üreticide kalır.
 */
@RestController
@RequiredArgsConstructor
public class InternalEventController {

    private static final String MESSAGE_SENT = "MessageSent";
    private static final String MESSAGING = "messaging-service";

    private static final String SOCIAL = "social-service";
    private static final Set<String> FRIEND_EVENTS =
            Set.of(FriendEventHandler.REQUEST_SENT, FriendEventHandler.REQUEST_ACCEPTED);

    private final MessageSentEventHandler messageSent;
    private final FriendEventHandler friendEvents;
    private final EventNotificationHandler eventNotifications;
    private final CommunityNotificationHandler communityNotifications;
    private final NewsNotificationHandler newsNotifications;

    @PostMapping("/internal/events")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void receive(@Valid @RequestBody InboundEventRequest event, @AuthenticationPrincipal Jwt token) {
        if (!(TokenClaims.SERVICE_SUBJECT_PREFIX + event.producer()).equals(token.getSubject())) {
            throw new AccessDeniedException("The service token does not belong to the declared producer");
        }
        if (event.eventVersion() != 1) {
            throw unsupported();
        }
        String type = event.eventType();
        switch (event.producer()) {
            case MESSAGING -> {
                require(MESSAGE_SENT.equals(type));
                messageSent.handle(event.eventId(), event.aggregateId(), event.payload());
            }
            case SOCIAL -> {
                require(FRIEND_EVENTS.contains(type));
                friendEvents.handle(event.eventId(), type, event.payload());
            }
            case EventNotificationHandler.PRODUCER -> {
                require(EventNotificationHandler.EVENT_TYPES.contains(type));
                eventNotifications.handle(event.eventId(), type, event.aggregateId(), event.payload());
            }
            case CommunityNotificationHandler.PRODUCER -> {
                require(CommunityNotificationHandler.EVENT_TYPES.contains(type));
                communityNotifications.handle(event.eventId(), type, event.aggregateId(), event.payload());
            }
            case NewsNotificationHandler.PRODUCER -> {
                require(NewsNotificationHandler.EVENT_TYPES.contains(type));
                newsNotifications.handle(event.eventId(), type, event.aggregateId(), event.payload());
            }
            default -> throw unsupported();
        }
    }

    private static void require(boolean supported) {
        if (!supported) {
            throw unsupported();
        }
    }

    private static NotificationException unsupported() {
        return new NotificationException(NotificationErrorCode.UNSUPPORTED_EVENT);
    }
}
