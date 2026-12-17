package com.ltz.notification.api.controller;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;

import com.jayway.jsonpath.JsonPath;
import com.ltz.notification.IntegrationTestSupport;

/** NOT-EVT-01/02/03: event-service olayları etkinliğin katılımcılarına bildirilir; hedef etkinliktir. */
class EventNotificationTest extends IntegrationTestSupport {

    private final UUID eventId = UUID.randomUUID();
    private final UUID organizer = UUID.randomUUID();
    private final UUID player = UUID.randomUUID();

    private Map<String, Object> envelope(String type, int version, Map<String, Object> payload) {
        return Map.of("eventId", UUID.randomUUID().toString(), "eventType", type, "eventVersion", version,
                "occurredAt", Instant.now().toString(), "producer", "event-service",
                "aggregateId", eventId.toString(), "payload", payload);
    }

    private Map<String, Object> payload(UUID... recipients) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("eventId", eventId.toString());
        payload.put("title", "  Turnuva  ");
        payload.put("recipientIds", List.of(recipients).stream().map(UUID::toString).toList());
        return payload;
    }

    private static String eventToken() {
        return serviceBearer("event-service", "events:ingest", UnaryOperator.identity());
    }

    @Test
    void reminderReachesParticipantsWithTheRemainingTime() throws Exception {
        Map<String, Object> payload = payload(player);
        payload.put("startsAt", Instant.now().plus(2, ChronoUnit.HOURS).toString());

        ingest(eventToken(), envelope("EventReminderDue", 1, payload)).andExpect(status().isNoContent());

        list(player, "").andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].type").value("EVENT_REMINDER"))
                .andExpect(jsonPath("$.items[0].subjectId").value(eventId.toString()))
                .andExpect(jsonPath("$.items[0].read").value(false))
                .andExpect(jsonPath("$.items[0].event.title").value("Turnuva"))
                .andExpect(jsonPath("$.items[0].event.minutesUntilStart").value(120))
                .andExpect(jsonPath("$.items[0].event.startsAt").exists())
                .andExpect(jsonPath("$.items[0].event.scheduleChanged").doesNotExist());
        unreadCount(player).andExpect(jsonPath("$.count").value(1));
    }

    @Test
    void cancellationNotifiesEveryParticipantButTheActor() throws Exception {
        Map<String, Object> payload = payload(player, organizer);
        payload.put("actorId", organizer.toString());

        ingest(eventToken(), envelope("EventCancelled", 1, payload)).andExpect(status().isNoContent());

        list(player, "").andExpect(jsonPath("$.items[0].type").value("EVENT_CANCELLED"))
                .andExpect(jsonPath("$.items[0].actorId").value(organizer.toString()))
                .andExpect(jsonPath("$.items[0].event.title").value("Turnuva"))
                .andExpect(jsonPath("$.items[0].event.startsAt").doesNotExist());
        unreadCount(organizer).andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void updatesOfOneEventStayInOneUnreadNotificationWithTheLatestDetails() throws Exception {
        Map<String, Object> schedule = payload(player);
        schedule.put("changedFields", List.of("startsAt", "endsAt"));
        schedule.put("startsAt", "2027-01-10T18:00:00Z");
        schedule.put("endsAt", "2027-01-10T20:00:00Z");
        Map<String, Object> description = payload(player);
        description.put("changedFields", List.of("description"));

        ingest(eventToken(), envelope("EventUpdated", 1, schedule)).andExpect(status().isNoContent());
        list(player, "").andExpect(jsonPath("$.items[0].event.scheduleChanged").value(true))
                .andExpect(jsonPath("$.items[0].event.startsAt").value("2027-01-10T18:00:00Z"));

        ingest(eventToken(), envelope("EventUpdated", 1, description)).andExpect(status().isNoContent());
        list(player, "").andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].type").value("EVENT_UPDATED"))
                .andExpect(jsonPath("$.items[0].count").value(2))
                .andExpect(jsonPath("$.items[0].event.scheduleChanged").value(false))
                .andExpect(jsonPath("$.items[0].event.startsAt").doesNotExist());
    }

    @Test
    void reminderOfAStartedEventIsConsumedWithoutANotification() throws Exception {
        Map<String, Object> payload = payload(player);
        payload.put("startsAt", Instant.now().minus(1, ChronoUnit.MINUTES).toString());

        ingest(eventToken(), envelope("EventReminderDue", 1, payload)).andExpect(status().isNoContent());

        unreadCount(player).andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void sameEventIsAppliedOnce() throws Exception {
        Map<String, Object> event = envelope("EventCancelled", 1, payload(player));

        ingest(eventToken(), event).andExpect(status().isNoContent());
        ingest(eventToken(), event).andExpect(status().isNoContent());

        list(player, "").andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].count").value(1));
    }

    @Test
    void brokenPayloadIsRejectedWithoutSideEffects() throws Exception {
        Map<String, Object> unknownField = payload(player);
        unknownField.put("changedFields", List.of("organizer"));
        Map<String, Object> longTitle = payload(player);
        longTitle.put("title", "x".repeat(121));
        Map<String, Object> badRecipients = payload(player);
        badRecipients.put("recipientIds", "single");
        Map<String, Object> otherEvent = payload(player);
        otherEvent.put("eventId", UUID.randomUUID().toString());

        ingest(eventToken(), envelope("EventUpdated", 1, unknownField)).andExpect(status().isBadRequest());
        ingest(eventToken(), envelope("EventCancelled", 1, longTitle)).andExpect(status().isBadRequest());
        ingest(eventToken(), envelope("EventCancelled", 1, badRecipients)).andExpect(status().isBadRequest());
        ingest(eventToken(), envelope("EventCancelled", 1, otherEvent)).andExpect(status().isBadRequest());

        unreadCount(player).andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void unknownVersionIsRefusedSoTheProducerKeepsIt() throws Exception {
        ingest(eventToken(), envelope("EventCancelled", 2, payload(player)))
                .andExpect(status().isUnprocessableContent());

        unreadCount(player).andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void anotherServiceCannotProduceEventNotifications() throws Exception {
        ingest(ingestToken(), envelope("EventCancelled", 1, payload(player))).andExpect(status().isForbidden());

        Map<String, Object> forged = new HashMap<>(envelope("EventCancelled", 1, payload(player)));
        forged.put("producer", "messaging-service");
        ingest(ingestToken(), forged).andExpect(status().isUnprocessableContent());

        unreadCount(player).andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void eventNotificationIsReadLikeAnyOther() throws Exception {
        ingest(eventToken(), envelope("EventCancelled", 1, payload(player))).andExpect(status().isNoContent());
        String id = JsonPath.read(body(list(player, "")), "$.items[0].id");

        markRead(player, id).andExpect(status().isNoContent());

        list(player, "").andExpect(jsonPath("$.items[0].read").value(true));
        unreadCount(player).andExpect(jsonPath("$.count").value(0));
    }
}
