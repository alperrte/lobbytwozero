package com.ltz.notification.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;

import com.jayway.jsonpath.JsonPath;
import com.ltz.notification.IntegrationTestSupport;

/**
 * COM-18: community-service olayları gönderi sahibine (ve yanıtta üst yorumun yazarına) bildirilir; hedef gönderidir.
 * Zarflar community-service {@code InteractionEvents} + {@code OutboxDispatcher} gövdesiyle aynıdır.
 */
class CommunityNotificationTest extends IntegrationTestSupport {

    private final UUID post = UUID.randomUUID();
    private final UUID owner = UUID.randomUUID();
    private final UUID voter = UUID.randomUUID();
    private final UUID other = UUID.randomUUID();

    private static String communityToken() {
        return serviceBearer("community-service", "events:ingest", UnaryOperator.identity());
    }

    private static String authToken(UUID account) {
        return serviceBearer("auth-service", "account:erase",
                claims -> claims.claim("account_id", account.toString()));
    }

    private int remembered(Map<String, Object> envelope) {
        Integer rows = jdbc.queryForObject("select count(*) from inbox_events where event_id = ?::uuid",
                Integer.class, envelope.get("eventId"));
        return rows == null ? 0 : rows;
    }

    private static Map<String, Object> envelope(String type, int version, UUID aggregateId,
                                                Map<String, Object> payload) {
        return Map.of("eventId", UUID.randomUUID().toString(), "eventType", type, "eventVersion", version,
                "occurredAt", Instant.now().toString(), "producer", "community-service",
                "aggregateId", aggregateId.toString(), "payload", payload);
    }

    private Map<String, Object> vote(String type, UUID actor) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("postId", post.toString());
        payload.put("actorId", actor.toString());
        payload.put("recipientId", owner.toString());
        return envelope(type, 1, post, payload);
    }

    private Map<String, Object> comment(UUID commentId, UUID actor, UUID parentAuthor, UUID... recipients) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("commentId", commentId.toString());
        payload.put("postId", post.toString());
        payload.put("parentCommentId", parentAuthor == null ? null : UUID.randomUUID().toString());
        payload.put("parentAuthorId", parentAuthor == null ? null : parentAuthor.toString());
        payload.put("actorId", actor.toString());
        payload.put("recipientIds", Arrays.stream(recipients).map(UUID::toString).toList());
        payload.put("isReply", parentAuthor != null);
        return envelope("CommentCreated", 1, commentId, payload);
    }

    @Test
    void upvoteNotifiesThePostOwnerWithThePostAsTarget() throws Exception {
        ingest(communityToken(), vote("PostLiked", voter)).andExpect(status().isNoContent());

        list(owner, "").andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].type").value("POST_UPVOTED"))
                .andExpect(jsonPath("$.items[0].subjectId").value(post.toString()))
                .andExpect(jsonPath("$.items[0].actorId").value(voter.toString()))
                .andExpect(jsonPath("$.items[0].count").value(1))
                .andExpect(jsonPath("$.items[0].community.postId").value(post.toString()))
                .andExpect(jsonPath("$.items[0].community.commentId").doesNotExist())
                .andExpect(jsonPath("$.items[0].event").doesNotExist());
        unreadCount(owner).andExpect(jsonPath("$.count").value(1));
        unreadCount(voter).andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void downvoteIsConsumedWithoutANotification() throws Exception {
        Map<String, Object> downvote = vote("PostDownvoted", voter);

        ingest(communityToken(), downvote).andExpect(status().isNoContent());
        ingest(communityToken(), downvote).andExpect(status().isNoContent());

        list(owner, "").andExpect(jsonPath("$.items.length()").value(0));
        unreadCount(owner).andExpect(jsonPath("$.count").value(0));
        assertThat(remembered(downvote)).isEqualTo(1);
        Integer stored = jdbc.queryForObject("select count(*) from notifications where type = 'POST_DOWNVOTED'",
                Integer.class);
        assertThat(stored).isZero();
    }

    @Test
    void downvoteDoesNotTouchTheUpvoteNotificationOfThePost() throws Exception {
        ingest(communityToken(), vote("PostLiked", voter)).andExpect(status().isNoContent());
        ingest(communityToken(), vote("PostDownvoted", other)).andExpect(status().isNoContent());

        list(owner, "").andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].type").value("POST_UPVOTED"))
                .andExpect(jsonPath("$.items[0].actorId").value(voter.toString()))
                .andExpect(jsonPath("$.items[0].count").value(1));
    }

    @Test
    void aLegacyDownvoteNotificationIsStillListedAndHidesWhoVoted() throws Exception {
        jdbc.update("insert into notifications (id, user_id, type, title_key, params, target_type, target_id, "
                        + "source_event_id, actor_id, created_at, updated_at) values (?, ?, 'POST_DOWNVOTED', "
                        + "'notification.postDownvoted', jsonb_build_object('count', 1), 'POST', ?, ?, ?, "
                        + "now() - interval '1 hour', now() - interval '1 hour')",
                UUID.randomUUID(), owner, post, UUID.randomUUID(), voter);

        list(owner, "").andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].type").value("POST_DOWNVOTED"))
                .andExpect(jsonPath("$.items[0].actorId").isEmpty())
                .andExpect(jsonPath("$.items[0].community.postId").value(post.toString()));
        unreadCount(owner).andExpect(jsonPath("$.count").value(1));
    }

    @Test
    void votesOfOnePostStayInOneNotificationAndARepeatedVoterIsNotCountedTwice() throws Exception {
        ingest(communityToken(), vote("PostLiked", voter)).andExpect(status().isNoContent());
        ingest(communityToken(), vote("PostLiked", voter)).andExpect(status().isNoContent());
        list(owner, "").andExpect(jsonPath("$.items[0].count").value(1));

        ingest(communityToken(), vote("PostLiked", other)).andExpect(status().isNoContent());

        list(owner, "").andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].count").value(2))
                .andExpect(jsonPath("$.items[0].actorId").value(other.toString()));
    }

    @Test
    void sameEventIsAppliedOnce() throws Exception {
        Map<String, Object> event = vote("PostLiked", voter);

        ingest(communityToken(), event).andExpect(status().isNoContent());
        ingest(communityToken(), event).andExpect(status().isNoContent());

        list(owner, "").andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].count").value(1));
    }

    @Test
    void ownInteractionNeverNotifies() throws Exception {
        ingest(communityToken(), vote("PostLiked", owner)).andExpect(status().isNoContent());
        ingest(communityToken(), comment(UUID.randomUUID(), owner, null, owner)).andExpect(status().isNoContent());

        unreadCount(owner).andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void everyCommentOnThePostIsItsOwnNotification() throws Exception {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        UUID third = UUID.randomUUID();

        ingest(communityToken(), comment(first, voter, null, owner)).andExpect(status().isNoContent());
        list(owner, "").andExpect(jsonPath("$.items[0].type").value("POST_COMMENTED"))
                .andExpect(jsonPath("$.items[0].subjectId").value(post.toString()))
                .andExpect(jsonPath("$.items[0].community.postId").value(post.toString()))
                .andExpect(jsonPath("$.items[0].community.commentId").value(first.toString()))
                .andExpect(jsonPath("$.items[0].community.reply").value(false));

        ingest(communityToken(), comment(second, other, null, owner)).andExpect(status().isNoContent());
        ingest(communityToken(), comment(third, voter, null, owner)).andExpect(status().isNoContent());

        // En yeni üstte; her biri kendi yorumunu, yazarını ve sayacı 1 olarak taşır.
        list(owner, "").andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.items[0].community.commentId").value(third.toString()))
                .andExpect(jsonPath("$.items[0].actorId").value(voter.toString()))
                .andExpect(jsonPath("$.items[0].count").value(1))
                .andExpect(jsonPath("$.items[1].community.commentId").value(second.toString()))
                .andExpect(jsonPath("$.items[1].actorId").value(other.toString()))
                .andExpect(jsonPath("$.items[1].count").value(1))
                .andExpect(jsonPath("$.items[2].community.commentId").value(first.toString()))
                .andExpect(jsonPath("$.items[2].count").value(1));
        unreadCount(owner).andExpect(jsonPath("$.count").value(3));
        Integer ids = jdbc.queryForObject("select count(distinct id) from notifications where user_id = ?",
                Integer.class, owner);
        assertThat(ids).isEqualTo(3);
    }

    @Test
    void everyReplyToACommentIsItsOwnNotification() throws Exception {
        UUID firstReply = UUID.randomUUID();
        UUID secondReply = UUID.randomUUID();

        ingest(communityToken(), comment(firstReply, voter, other, owner, other)).andExpect(status().isNoContent());
        ingest(communityToken(), comment(secondReply, owner, other, owner, other)).andExpect(status().isNoContent());

        list(other, "").andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].community.commentId").value(secondReply.toString()))
                .andExpect(jsonPath("$.items[0].community.reply").value(true))
                .andExpect(jsonPath("$.items[1].community.commentId").value(firstReply.toString()))
                .andExpect(jsonPath("$.items[1].community.reply").value(true));
        // Gönderi sahibi kendi yanıtı için bildirim almaz; ilk yanıt gönderisine yorum olarak gelir.
        list(owner, "").andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].community.commentId").value(firstReply.toString()));
    }

    @Test
    void theSameCommentEventProcessedTwiceCreatesOneNotification() throws Exception {
        Map<String, Object> event = comment(UUID.randomUUID(), voter, null, owner);

        ingest(communityToken(), event).andExpect(status().isNoContent());
        // Inbox kaydı kaybolsa bile (ör. saklama süresi dolduktan sonra yeniden gönderim) satır tekrar açılmaz.
        jdbc.update("delete from inbox_events where event_id = ?::uuid", event.get("eventId"));
        ingest(communityToken(), event).andExpect(status().isNoContent());

        list(owner, "").andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].count").value(1));
    }

    @Test
    void aLegacyMergedCommentNotificationIsKeptAndNewCommentsAreSeparate() throws Exception {
        UUID legacyComment = UUID.randomUUID();
        jdbc.update("insert into notifications (id, user_id, type, title_key, params, target_type, target_id, "
                        + "source_event_id, actor_id, created_at, updated_at) values (?, ?, 'POST_COMMENTED', "
                        + "'notification.postCommented', jsonb_build_object('commentId', ?::text, 'reply', false, "
                        + "'count', 2), 'POST', ?, ?, ?, now() - interval '1 hour', now() - interval '1 hour')",
                UUID.randomUUID(), owner, legacyComment.toString(), post, UUID.randomUUID(), other);
        UUID fresh = UUID.randomUUID();

        ingest(communityToken(), comment(fresh, voter, null, owner)).andExpect(status().isNoContent());

        list(owner, "").andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].community.commentId").value(fresh.toString()))
                .andExpect(jsonPath("$.items[0].count").value(1))
                .andExpect(jsonPath("$.items[1].community.commentId").value(legacyComment.toString()))
                .andExpect(jsonPath("$.items[1].count").value(2));
    }

    @Test
    void replyTellsTheParentAuthorThatTheirCommentWasAnswered() throws Exception {
        UUID reply = UUID.randomUUID();

        ingest(communityToken(), comment(reply, voter, other, owner, other)).andExpect(status().isNoContent());

        list(other, "").andExpect(jsonPath("$.items[0].type").value("POST_COMMENTED"))
                .andExpect(jsonPath("$.items[0].community.commentId").value(reply.toString()))
                .andExpect(jsonPath("$.items[0].community.reply").value(true));
        list(owner, "").andExpect(jsonPath("$.items[0].community.reply").value(false));
    }

    @Test
    void commentEventWithoutParentAuthorIsAPlainComment() throws Exception {
        Map<String, Object> event = new HashMap<>(comment(UUID.randomUUID(), voter, other, owner));
        @SuppressWarnings("unchecked")
        Map<String, Object> payload = new HashMap<>((Map<String, Object>) event.get("payload"));
        payload.remove("parentAuthorId");
        event.put("payload", payload);

        ingest(communityToken(), event).andExpect(status().isNoContent());

        list(owner, "").andExpect(jsonPath("$.items[0].community.reply").value(false));
    }

    @Test
    void repostIsConsumedWithoutANotification() throws Exception {
        Map<String, Object> payload = Map.of("postId", post.toString(), "repostId", UUID.randomUUID().toString(),
                "actorId", voter.toString(), "recipientId", owner.toString());

        Map<String, Object> repost = envelope("PostReposted", 1, post, payload);

        ingest(communityToken(), repost).andExpect(status().isNoContent());

        unreadCount(owner).andExpect(jsonPath("$.count").value(0));
        assertThat(remembered(repost)).isEqualTo(1);
    }

    @Test
    void erasedActorProducesNoNotification() throws Exception {
        erase(authToken(voter), voter).andExpect(status().isNoContent());

        ingest(communityToken(), vote("PostLiked", voter)).andExpect(status().isNoContent());

        unreadCount(owner).andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void brokenPayloadIsRejectedWithoutSideEffects() throws Exception {
        Map<String, Object> otherPost = new HashMap<>(vote("PostLiked", voter));
        otherPost.put("aggregateId", UUID.randomUUID().toString());
        Map<String, Object> tooManyRecipients = comment(UUID.randomUUID(), voter, null, owner, other,
                UUID.randomUUID());
        Map<String, Object> noRecipient = new HashMap<>(vote("PostDownvoted", voter));
        noRecipient.put("payload", Map.of("postId", post.toString(), "actorId", voter.toString()));
        Map<String, Object> replyFlag = new HashMap<>(comment(UUID.randomUUID(), voter, null, owner));
        @SuppressWarnings("unchecked")
        Map<String, Object> replyPayload = new HashMap<>((Map<String, Object>) replyFlag.get("payload"));
        replyPayload.put("isReply", "yes");
        replyFlag.put("payload", replyPayload);

        ingest(communityToken(), otherPost).andExpect(status().isBadRequest());
        ingest(communityToken(), tooManyRecipients).andExpect(status().isBadRequest());
        ingest(communityToken(), noRecipient).andExpect(status().isBadRequest());
        ingest(communityToken(), replyFlag).andExpect(status().isBadRequest());

        unreadCount(owner).andExpect(jsonPath("$.count").value(0));
        assertThat(remembered(otherPost) + remembered(tooManyRecipients) + remembered(noRecipient)
                + remembered(replyFlag)).isZero();
    }

    @Test
    void unknownCommunityEventOrVersionIsRefusedSoTheProducerKeepsIt() throws Exception {
        ingest(communityToken(), envelope("ContentReported", 1, post, Map.of())).andExpect(
                status().isUnprocessableContent());
        Map<String, Object> nextVersion = new HashMap<>(vote("PostLiked", voter));
        nextVersion.put("eventVersion", 2);
        ingest(communityToken(), nextVersion).andExpect(status().isUnprocessableContent());

        unreadCount(owner).andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void anotherServiceCannotProduceCommunityNotifications() throws Exception {
        ingest(ingestToken(), vote("PostLiked", voter)).andExpect(status().isForbidden());

        Map<String, Object> forged = new HashMap<>(vote("PostLiked", voter));
        forged.put("producer", "messaging-service");
        ingest(ingestToken(), forged).andExpect(status().isUnprocessableContent());

        unreadCount(owner).andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void communityNotificationIsReadLikeAnyOtherAndNewVotesOpenANewOne() throws Exception {
        ingest(communityToken(), vote("PostLiked", voter)).andExpect(status().isNoContent());
        String id = JsonPath.read(body(list(owner, "")), "$.items[0].id");

        markRead(owner, id).andExpect(status().isNoContent());
        ingest(communityToken(), vote("PostLiked", other)).andExpect(status().isNoContent());

        list(owner, "").andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].read").value(false))
                .andExpect(jsonPath("$.items[0].count").value(1))
                .andExpect(jsonPath("$.items[1].read").value(true));
        unreadCount(owner).andExpect(jsonPath("$.count").value(1));
    }

    @Test
    void erasingTheVoterRemovesTheirNotifications() throws Exception {
        ingest(communityToken(), vote("PostLiked", voter)).andExpect(status().isNoContent());

        erase(authToken(voter), voter).andExpect(status().isNoContent());

        list(owner, "").andExpect(jsonPath("$.items.length()").value(0));
        List<Map<String, Object>> rows = jdbc.queryForList("select id from notifications where user_id = ?", owner);
        assertThat(rows).isEmpty();
    }
}
