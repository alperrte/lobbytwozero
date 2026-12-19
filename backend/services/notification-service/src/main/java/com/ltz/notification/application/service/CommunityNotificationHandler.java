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
import com.ltz.notification.infrastructure.persistence.repository.NotificationRepository.Origin;

import lombok.RequiredArgsConstructor;

/**
 * Topluluk olayları (community-service, COM-18), hepsi v1: {@code PostLiked} gönderi sahibine {@code POST_UPVOTED},
 * {@code CommentCreated} gönderi sahibine ve (yanıtsa) üst yorumun yazarına {@code POST_COMMENTED}.
 * {@code PostDownvoted} doğrulanır ve işlenmiş sayılır ama bildirim üretmez (2026-12-19: aşağı oy bildirilmez);
 * eski {@code POST_DOWNVOTED} kayıtları okunmaya devam eder ve aktörleri gizli kalır. Alıcıları community-service
 * belirler; işlemi yapan ({@code actorId}) alıcılardan yine de çıkarılır. {@code PostReposted} bildirim üretmeden
 * tüketilir (yeniden paylaşım bildirimi kapsam dışıdır; olay üreticide birikmesin). Yük inbox kaydından önce
 * doğrulanır; olay {@code eventId} ile bir kez uygulanır. Yukarı oy bildirimi gönderi başına toplanır: aynı
 * gönderinin okunmamış bildirimi aynı kişinin art arda tekrar eden oyunu saymaz. Yorum ve yanıt bildirimi
 * toplanmaz (V155): her yorum kendi bildirimidir ve kendi yorumunu açar.
 */
@Service
@RequiredArgsConstructor
public class CommunityNotificationHandler {

    public static final String PRODUCER = "community-service";
    public static final String POST_LIKED = "PostLiked";
    public static final String POST_DOWNVOTED = "PostDownvoted";
    public static final String COMMENT_CREATED = "CommentCreated";
    public static final String POST_REPOSTED = "PostReposted";
    public static final Set<String> EVENT_TYPES = Set.of(POST_LIKED, POST_DOWNVOTED, COMMENT_CREATED, POST_REPOSTED);

    public static final String UPVOTED = "POST_UPVOTED";
    public static final String DOWNVOTED = "POST_DOWNVOTED";
    public static final String COMMENTED = "POST_COMMENTED";

    /** Gönderi sahibi ve üst yorumun yazarı (community-service {@code InteractionEvents}). */
    static final int MAX_COMMENT_RECIPIENTS = 2;

    private static final String POST_ID = "postId";
    private static final int UUID_LENGTH = 36;

    private final NotificationRepository notifications;
    private final Clock clock;

    /**
     * Aşağı oy verenin kimliği alıcıya gösterilmez (taciz riski). Yeni aşağı oy bildirimi üretilmez; kural, bu karardan
     * önce yazılmış {@code POST_DOWNVOTED} kayıtları için geçerlidir.
     */
    public static boolean hidesActor(String type) {
        return DOWNVOTED.equals(type);
    }

    @Transactional
    public void handle(UUID eventId, String eventType, UUID aggregateId, Map<String, Object> payload) {
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        if (POST_REPOSTED.equals(eventType)) {
            notifications.lockForIngest();
            notifications.rememberEvent(eventId, eventType, PRODUCER, now);
            return;
        }
        UUID actor = uuid(payload.get("actorId"));
        UUID post = uuid(payload.get(POST_ID));
        List<Delivery> deliveries = COMMENT_CREATED.equals(eventType)
                ? comment(aggregateId, post, payload)
                : vote(eventType, aggregateId, post, payload);

        notifications.lockForIngest();
        if (!notifications.rememberEvent(eventId, eventType, PRODUCER, now) || notifications.isErased(actor)) {
            return;
        }
        deliveries.stream()
                .filter(delivery -> !delivery.recipient().equals(actor))
                .forEach(delivery -> notifications.addCommunity(new Origin(delivery.recipient(), actor, eventId, now),
                        delivery.type(), titleKey(delivery.type()), post, delivery.details()));
    }

    private static List<Delivery> vote(String eventType, UUID aggregateId, UUID post, Map<String, Object> payload) {
        if (!post.equals(aggregateId)) {
            throw invalid();
        }
        UUID recipient = uuid(payload.get("recipientId"));
        if (POST_DOWNVOTED.equals(eventType)) {
            return List.of();
        }
        return List.of(new Delivery(recipient, UPVOTED, new NotificationRepository.CommunityDetails(post, null, null)));
    }

    /**
     * Yanıt bildirimi üst yorumun yazarına "yorumuna yanıt" olarak gösterilir; {@code parentAuthorId} (eski olaylarda
     * yoksa) bilinmiyorsa düz yorum sayılır.
     */
    private static List<Delivery> comment(UUID aggregateId, UUID post, Map<String, Object> payload) {
        UUID comment = uuid(payload.get("commentId"));
        if (!comment.equals(aggregateId)) {
            throw invalid();
        }
        boolean isReply = bool(payload.get("isReply"));
        Object parentAuthorValue = payload.get("parentAuthorId");
        UUID parentAuthor = parentAuthorValue == null ? null : uuid(parentAuthorValue);
        return recipients(payload.get("recipientIds")).stream()
                .map(recipient -> new Delivery(recipient, COMMENTED, new NotificationRepository.CommunityDetails(
                        post, comment, isReply && recipient.equals(parentAuthor))))
                .toList();
    }

    private static String titleKey(String type) {
        return UPVOTED.equals(type) ? "notification.postUpvoted" : "notification.postCommented";
    }

    /** Sıralı ve tekil: eşzamanlı olaylar satırları aynı sırayla kilitler (deadlock olmaz). */
    private static List<UUID> recipients(Object value) {
        if (!(value instanceof List<?> list) || list.isEmpty() || list.size() > MAX_COMMENT_RECIPIENTS) {
            throw invalid();
        }
        return list.stream().map(CommunityNotificationHandler::uuid).distinct().sorted().toList();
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

    private record Delivery(UUID recipient, String type, NotificationRepository.CommunityDetails details) {
    }
}
