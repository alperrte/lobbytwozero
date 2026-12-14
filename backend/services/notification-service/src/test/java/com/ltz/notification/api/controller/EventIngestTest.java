package com.ltz.notification.api.controller;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;

import com.ltz.notification.IntegrationTestSupport;

class EventIngestTest extends IntegrationTestSupport {

    private final UUID sender = UUID.randomUUID();
    private final UUID recipient = UUID.randomUUID();
    private final UUID conversation = UUID.randomUUID();

    @Test
    void messageSentNotifiesEveryRecipientButNotTheSender() throws Exception {
        UUID other = UUID.randomUUID();

        ingest(ingestToken(), messageSent(UUID.randomUUID(), conversation, "GROUP", sender, recipient, other, sender))
                .andExpect(status().isNoContent());

        for (UUID user : new UUID[] {recipient, other}) {
            list(user, "").andExpect(jsonPath("$.items.length()").value(1))
                    .andExpect(jsonPath("$.items[0].type").value("MESSAGE"))
                    .andExpect(jsonPath("$.items[0].subjectId").value(conversation.toString()))
                    .andExpect(jsonPath("$.items[0].conversationType").value("GROUP"))
                    .andExpect(jsonPath("$.items[0].actorId").value(sender.toString()))
                    .andExpect(jsonPath("$.items[0].count").value(1))
                    .andExpect(jsonPath("$.items[0].read").value(false));
        }
        unreadCount(sender).andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void unreadMessagesOfOneConversationStayInOneNotification() throws Exception {
        deliver(conversation, sender, recipient);
        deliver(conversation, sender, recipient);

        list(recipient, "").andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].count").value(2));
        unreadCount(recipient).andExpect(jsonPath("$.count").value(1));

        markAllRead(recipient, "").andExpect(status().isNoContent());
        deliver(conversation, sender, recipient);

        list(recipient, "").andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].count").value(1))
                .andExpect(jsonPath("$.items[0].read").value(false));
    }

    @Test
    void sameEventIsAppliedOnlyOnce() throws Exception {
        Map<String, Object> event = messageSent(UUID.randomUUID(), conversation, "DIRECT", sender, recipient);

        ingest(ingestToken(), event).andExpect(status().isNoContent());
        ingest(ingestToken(), event).andExpect(status().isNoContent());

        list(recipient, "").andExpect(jsonPath("$.items[0].count").value(1));
    }

    @Test
    void onlyAServiceTokenOfTheProducerWithIngestScopeIsAccepted() throws Exception {
        Map<String, Object> event = messageSent(UUID.randomUUID(), conversation, "DIRECT", sender, recipient);

        ingest(bearer(sender), event).andExpect(status().isUnauthorized());
        ingest(serviceBearer("messaging-service", "account:erase", UnaryOperator.identity()), event)
                .andExpect(status().isForbidden());
        ingest(serviceBearer("community-service", "events:ingest", UnaryOperator.identity()), event)
                .andExpect(status().isForbidden());
        ingest(serviceBearer("messaging-service", "events:ingest", claims -> claims.audience("user-service")), event)
                .andExpect(status().isUnauthorized());

        unreadCount(recipient).andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void unknownEventsAreRefusedSoTheProducerKeepsThem() throws Exception {
        Map<String, Object> unknownType = new HashMap<>(
                messageSent(UUID.randomUUID(), conversation, "DIRECT", sender, recipient));
        unknownType.put("eventType", "SomethingElse");
        ingest(ingestToken(), unknownType).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_EVENT"));

        Map<String, Object> newVersion = new HashMap<>(
                messageSent(UUID.randomUUID(), conversation, "DIRECT", sender, recipient));
        newVersion.put("eventVersion", 2);
        ingest(ingestToken(), newVersion).andExpect(status().isUnprocessableContent());
    }

    @Test
    void brokenPayloadIsRejectedWithoutSideEffects() throws Exception {
        Map<String, Object> event = new HashMap<>(
                messageSent(UUID.randomUUID(), conversation, "DIRECT", sender, recipient));
        event.put("payload", Map.of("conversationId", conversation.toString(), "recipientIds", "not-a-list"));

        ingest(ingestToken(), event).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_EVENT"));
        unreadCount(recipient).andExpect(jsonPath("$.count").value(0));
    }
}
