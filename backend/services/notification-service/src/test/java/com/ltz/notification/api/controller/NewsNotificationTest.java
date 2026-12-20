package com.ltz.notification.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;

import com.jayway.jsonpath.JsonPath;
import com.ltz.notification.IntegrationTestSupport;

/**
 * Haber bildirimleri (content-service, 2026-12-19): habere yukarı oy ve yorum/yanıt haber sahibine (yanıtta üst yorumun
 * yazarına) bildirilir; hedef haberdir ({@code NEWS}). Zarflar content-service {@code NewsInteractionEvents} +
 * {@code OutboxDispatcher} gövdesiyle aynıdır. Topluluk bildirimlerinin davranışı değişmez.
 */
class NewsNotificationTest extends IntegrationTestSupport {

    private final UUID news = UUID.randomUUID();
    private final UUID owner = UUID.randomUUID();
    private final UUID voter = UUID.randomUUID();
    private final UUID other = UUID.randomUUID();

    private static String contentToken() {
        return serviceBearer("content-service", "events:ingest", UnaryOperator.identity());
    }

    private static Map<String, Object> envelope(String type, UUID aggregateId, Map<String, Object> payload) {
        return Map.of("eventId", UUID.randomUUID().toString(), "eventType", type, "eventVersion", 1,
                "occurredAt", Instant.now().toString(), "producer", "content-service",
                "aggregateId", aggregateId.toString(), "payload", payload);
    }

    private Map<String, Object> upvote(UUID actor) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("contentId", news.toString());
        payload.put("actorId", actor.toString());
        payload.put("recipientId", owner.toString());
        return envelope("NewsUpvoted", news, payload);
    }

    private Map<String, Object> comment(UUID commentId, UUID actor, UUID parentAuthor, UUID... recipients) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("commentId", commentId.toString());
        payload.put("contentId", news.toString());
        payload.put("parentCommentId", parentAuthor == null ? null : UUID.randomUUID().toString());
        payload.put("parentAuthorId", parentAuthor == null ? null : parentAuthor.toString());
        payload.put("actorId", actor.toString());
        payload.put("recipientIds", Arrays.stream(recipients).map(UUID::toString).toList());
        payload.put("isReply", parentAuthor != null);
        return envelope("NewsCommented", commentId, payload);
    }

    @Test
    void upvoteNotifiesTheNewsOwnerWithTheNewsAsTarget() throws Exception {
        ingest(contentToken(), upvote(voter)).andExpect(status().isNoContent());

        list(owner, "").andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].type").value("NEWS_UPVOTED"))
                .andExpect(jsonPath("$.items[0].subjectId").value(news.toString()))
                .andExpect(jsonPath("$.items[0].actorId").value(voter.toString()))
                .andExpect(jsonPath("$.items[0].count").value(1))
                .andExpect(jsonPath("$.items[0].news.contentId").value(news.toString()))
                .andExpect(jsonPath("$.items[0].news.commentId").doesNotExist())
                .andExpect(jsonPath("$.items[0].community").doesNotExist());
        unreadCount(owner).andExpect(jsonPath("$.count").value(1));
        unreadCount(voter).andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void upvotesOfOneNewsMergeAndTheSameEventIsAppliedOnce() throws Exception {
        Map<String, Object> first = upvote(voter);
        ingest(contentToken(), first).andExpect(status().isNoContent());
        ingest(contentToken(), first).andExpect(status().isNoContent());
        ingest(contentToken(), upvote(voter)).andExpect(status().isNoContent());
        list(owner, "").andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.items[0].count").value(1));

        ingest(contentToken(), upvote(other)).andExpect(status().isNoContent());

        list(owner, "").andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].count").value(2))
                .andExpect(jsonPath("$.items[0].actorId").value(other.toString()));
    }

    @Test
    void everyCommentIsItsOwnNotificationAndARepeatedEventCreatesOne() throws Exception {
        UUID first = UUID.randomUUID();
        Map<String, Object> firstEvent = comment(first, voter, null, owner);
        ingest(contentToken(), firstEvent).andExpect(status().isNoContent());
        ingest(contentToken(), firstEvent).andExpect(status().isNoContent());
        ingest(contentToken(), comment(UUID.randomUUID(), other, null, owner)).andExpect(status().isNoContent());

        list(owner, "").andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].type").value("NEWS_COMMENTED"))
                .andExpect(jsonPath("$.items[1].news.commentId").value(first.toString()))
                .andExpect(jsonPath("$.items[1].news.contentId").value(news.toString()));
        unreadCount(owner).andExpect(jsonPath("$.count").value(2));
    }

    @Test
    void replyTellsTheParentAuthorThatTheirCommentWasAnswered() throws Exception {
        ingest(contentToken(), comment(UUID.randomUUID(), voter, other, owner, other)).andExpect(status().isNoContent());

        list(other, "").andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].news.reply").value(true));
        list(owner, "").andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].news.reply").value(false));
    }

    @Test
    void ownInteractionNeverNotifies() throws Exception {
        Map<String, Object> payload = new HashMap<>();
        payload.put("contentId", news.toString());
        payload.put("actorId", owner.toString());
        payload.put("recipientId", owner.toString());
        ingest(contentToken(), envelope("NewsUpvoted", news, payload)).andExpect(status().isNoContent());

        list(owner, "").andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    void newsNotificationIsReadLikeAnyOtherAndANewUpvoteOpensANewOne() throws Exception {
        ingest(contentToken(), upvote(voter)).andExpect(status().isNoContent());
        String id = JsonPath.read(body(list(owner, "")), "$.items[0].id");
        markRead(owner, id).andExpect(status().isNoContent());
        unreadCount(owner).andExpect(jsonPath("$.count").value(0));

        ingest(contentToken(), upvote(other)).andExpect(status().isNoContent());

        list(owner, "").andExpect(jsonPath("$.items.length()").value(2));
        unreadCount(owner).andExpect(jsonPath("$.count").value(1));
    }

    @Test
    void unknownNewsEventIsRefusedSoTheProducerKeepsIt() throws Exception {
        Map<String, Object> payload = new HashMap<>();
        payload.put("contentId", news.toString());
        payload.put("actorId", voter.toString());
        payload.put("recipientId", owner.toString());
        ingest(contentToken(), envelope("NewsDownvoted", news, payload)).andExpect(status().isUnprocessableContent());

        list(owner, "").andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    void anotherServiceCannotProduceNewsNotifications() throws Exception {
        String communityToken = serviceBearer("community-service", "events:ingest", UnaryOperator.identity());

        ingest(communityToken, upvote(voter)).andExpect(status().isForbidden());

        list(owner, "").andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    void brokenPayloadIsRejectedWithoutSideEffects() throws Exception {
        Map<String, Object> payload = new HashMap<>();
        payload.put("contentId", UUID.randomUUID().toString());
        payload.put("actorId", voter.toString());
        payload.put("recipientId", owner.toString());
        Map<String, Object> mismatched = envelope("NewsUpvoted", news, payload);

        ingest(contentToken(), mismatched).andExpect(status().is4xxClientError());

        Integer remembered = jdbc.queryForObject("select count(*) from inbox_events where event_id = ?::uuid",
                Integer.class, mismatched.get("eventId"));
        assertThat(remembered).isZero();
        list(owner, "").andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    void communityCommentAndNewsCommentForTheSameRecipientStaySeparate() throws Exception {
        Map<String, Object> communityPayload = new HashMap<>();
        UUID communityComment = UUID.randomUUID();
        communityPayload.put("commentId", communityComment.toString());
        communityPayload.put("postId", UUID.randomUUID().toString());
        communityPayload.put("parentCommentId", null);
        communityPayload.put("parentAuthorId", null);
        communityPayload.put("actorId", voter.toString());
        communityPayload.put("recipientIds", java.util.List.of(owner.toString()));
        communityPayload.put("isReply", false);
        Map<String, Object> communityEvent = Map.of("eventId", UUID.randomUUID().toString(), "eventType",
                "CommentCreated", "eventVersion", 1, "occurredAt", Instant.now().toString(), "producer",
                "community-service", "aggregateId", communityComment.toString(), "payload", communityPayload);
        ingest(serviceBearer("community-service", "events:ingest", UnaryOperator.identity()), communityEvent)
                .andExpect(status().isNoContent());
        ingest(contentToken(), comment(UUID.randomUUID(), voter, null, owner)).andExpect(status().isNoContent());

        list(owner, "").andExpect(jsonPath("$.items.length()").value(2));
        unreadCount(owner).andExpect(jsonPath("$.count").value(2));
    }
}
