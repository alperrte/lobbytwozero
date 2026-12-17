package com.ltz.notification.api.controller;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;

import com.ltz.notification.IntegrationTestSupport;

/** SOC-13: arkadaşlık isteği alıcıya, kabul isteği gönderene bildirilir. */
class FriendEventTest extends IntegrationTestSupport {

    private final UUID sender = UUID.randomUUID();
    private final UUID receiver = UUID.randomUUID();

    private Map<String, Object> event(String type, UUID eventId) {
        UUID requestId = UUID.randomUUID();
        return Map.of("eventId", eventId.toString(), "eventType", type, "eventVersion", 1,
                "occurredAt", Instant.now().toString(), "producer", "social-service",
                "aggregateId", requestId.toString(),
                "payload", Map.of("requestId", requestId.toString(), "senderId", sender.toString(),
                        "receiverId", receiver.toString()));
    }

    private static String socialToken() {
        return serviceBearer("social-service", "events:ingest", UnaryOperator.identity());
    }

    private void send(String type) throws Exception {
        ingest(socialToken(), event(type, UUID.randomUUID())).andExpect(status().isNoContent());
    }

    @Test
    void friendRequestNotifiesOnlyTheReceiver() throws Exception {
        send("FriendRequestSent");

        list(receiver, "").andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].type").value("FRIEND_REQUEST"))
                .andExpect(jsonPath("$.items[0].actorId").value(sender.toString()))
                .andExpect(jsonPath("$.items[0].subjectId").value(sender.toString()))
                .andExpect(jsonPath("$.items[0].read").value(false));
        unreadCount(sender).andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void acceptanceNotifiesTheSenderAndClosesTheReceiversRequest() throws Exception {
        send("FriendRequestSent");
        send("FriendRequestAccepted");

        list(sender, "").andExpect(jsonPath("$.items[0].type").value("FRIEND_REQUEST_ACCEPTED"))
                .andExpect(jsonPath("$.items[0].actorId").value(receiver.toString()))
                .andExpect(jsonPath("$.items[0].read").value(false));
        unreadCount(receiver).andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void sameFriendEventIsAppliedOnce() throws Exception {
        Map<String, Object> event = event("FriendRequestSent", UUID.randomUUID());

        ingest(socialToken(), event).andExpect(status().isNoContent());
        ingest(socialToken(), event).andExpect(status().isNoContent());

        list(receiver, "").andExpect(jsonPath("$.items[0].count").value(1));
    }

    @Test
    void anotherServiceCannotProduceFriendEvents() throws Exception {
        Map<String, Object> forged = new java.util.HashMap<>(event("FriendRequestSent", UUID.randomUUID()));
        forged.put("producer", "messaging-service");

        ingest(ingestToken(), forged).andExpect(status().isUnprocessableContent());
        unreadCount(receiver).andExpect(jsonPath("$.count").value(0));
    }
}
