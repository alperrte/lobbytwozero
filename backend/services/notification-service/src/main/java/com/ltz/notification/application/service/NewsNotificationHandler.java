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
import com.ltz.notification.infrastructure.persistence.repository.NotificationRepository.NewsDetails;
import com.ltz.notification.infrastructure.persistence.repository.NotificationRepository.Origin;

import lombok.RequiredArgsConstructor;

/**
 * Haber olayları (content-service, 2026-12-19), hepsi v1. Topluluk bildirimleriyle ({@link CommunityNotificationHandler}) aynı
 * mantık: {@code NewsUpvoted} haber sahibine {@code NEWS_UPVOTED}; {@code NewsCommented} haber sahibine ve (yanıtsa) üst
 * yorumun yazarına {@code NEWS_COMMENTED}. Aşağı oy olayı yoktur (content-service üretmez). Alıcıları content-service
 * belirler; işlemi yapan ({@code actorId}) alıcılardan yine de çıkarılır, silinmiş hesabın etkileşimi bildirilmez. Yük inbox
 * kaydından önce doğrulanır; olay {@code eventId} ile bir kez uygulanır (tekrarlanan teslim mükerrer bildirim üretmez). Yukarı
 * oy bildirimi haber başına toplanır; yorum ve yanıt bildirimi toplanmaz (V156).
 */
@Service
@RequiredArgsConstructor
public class NewsNotificationHandler {

    public static final String PRODUCER = "content-service";
    public static final String NEWS_UPVOTED = "NewsUpvoted";
    public static final String NEWS_COMMENTED = "NewsCommented";
    public static final Set<String> EVENT_TYPES = Set.of(NEWS_UPVOTED, NEWS_COMMENTED);

    public static final String UPVOTED = "NEWS_UPVOTED";
    public static final String COMMENTED = "NEWS_COMMENTED";

    /** Haber sahibi ve üst yorumun yazarı (content-service {@code NewsInteractionEvents}). */
    static final int MAX_COMMENT_RECIPIENTS = 2;

    private static final String CONTENT_ID = "contentId";
    private static final int UUID_LENGTH = 36;

    private final NotificationRepository notifications;
    private final Clock clock;

    @Transactional
    public void handle(UUID eventId, String eventType, UUID aggregateId, Map<String, Object> payload) {
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        UUID actor = uuid(payload.get("actorId"));
        UUID content = uuid(payload.get(CONTENT_ID));
        List<Delivery> deliveries = NEWS_COMMENTED.equals(eventType)
                ? comment(aggregateId, content, payload)
                : vote(aggregateId, content, payload);

        notifications.lockForIngest();
        if (!notifications.rememberEvent(eventId, eventType, PRODUCER, now) || notifications.isErased(actor)) {
            return;
        }
        deliveries.stream()
                .filter(delivery -> !delivery.recipient().equals(actor))
                .forEach(delivery -> notifications.addNews(new Origin(delivery.recipient(), actor, eventId, now),
                        delivery.type(), titleKey(delivery.type()), content, delivery.details()));
    }

    private static List<Delivery> vote(UUID aggregateId, UUID content, Map<String, Object> payload) {
        if (!content.equals(aggregateId)) {
            throw invalid();
        }
        UUID recipient = uuid(payload.get("recipientId"));
        return List.of(new Delivery(recipient, UPVOTED, new NewsDetails(content, null, null)));
    }

    /** Yanıt bildirimi üst yorumun yazarına "yorumuna yanıt" olarak gösterilir. */
    private static List<Delivery> comment(UUID aggregateId, UUID content, Map<String, Object> payload) {
        UUID comment = uuid(payload.get("commentId"));
        if (!comment.equals(aggregateId)) {
            throw invalid();
        }
        boolean isReply = bool(payload.get("isReply"));
        Object parentAuthorValue = payload.get("parentAuthorId");
        UUID parentAuthor = parentAuthorValue == null ? null : uuid(parentAuthorValue);
        return recipients(payload.get("recipientIds")).stream()
                .map(recipient -> new Delivery(recipient, COMMENTED,
                        new NewsDetails(content, comment, isReply && recipient.equals(parentAuthor))))
                .toList();
    }

    private static String titleKey(String type) {
        return UPVOTED.equals(type) ? "notification.newsUpvoted" : "notification.newsCommented";
    }

    /** Sıralı ve tekil: eşzamanlı olaylar satırları aynı sırayla kilitler (deadlock olmaz). */
    private static List<UUID> recipients(Object value) {
        if (!(value instanceof List<?> list) || list.isEmpty() || list.size() > MAX_COMMENT_RECIPIENTS) {
            throw invalid();
        }
        return list.stream().map(NewsNotificationHandler::uuid).distinct().sorted().toList();
    }

    private static boolean bool(Object value) {
        if (value instanceof Boolean flag) {
            return flag;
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

    private record Delivery(UUID recipient, String type, NewsDetails details) {
    }
}
