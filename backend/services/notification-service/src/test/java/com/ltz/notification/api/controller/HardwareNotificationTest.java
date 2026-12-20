package com.ltz.notification.api.controller;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;

import com.ltz.notification.IntegrationTestSupport;

/** HW-13/HW-14: hardware-service {@code ContentRemoved} olayı içerik sahibine bildirim üretir. */
class HardwareNotificationTest extends IntegrationTestSupport {

    private final UUID owner = UUID.randomUUID();
    private final UUID product = UUID.randomUUID();
    private final UUID content = UUID.randomUUID();

    private static String hardwareToken() {
        return serviceBearer("hardware-service", "events:ingest", UnaryOperator.identity());
    }

    private Map<String, Object> envelope(Map<String, Object> payload) {
        return Map.of("eventId", UUID.randomUUID().toString(), "eventType", "ContentRemoved", "eventVersion", 1,
                "occurredAt", Instant.now().toString(), "producer", "hardware-service",
                "aggregateId", content.toString(), "payload", payload);
    }

    private Map<String, Object> reviewRemoved() {
        return envelope(Map.of("targetType", "HARDWARE_REVIEW", "targetId", content.toString(),
                "ownerId", owner.toString(), "productId", product.toString(), "productName", "Fixture GPU"));
    }

    @Test
    void aRemovedReviewNotifiesItsOwnerOnceAndTargetsTheProduct() throws Exception {
        Map<String, Object> event = reviewRemoved();

        ingest(hardwareToken(), event).andExpect(status().isOk())
                .andExpect(jsonPath("$.eventId").value(event.get("eventId")))
                .andExpect(jsonPath("$.outcome").value("PROCESSED"));
        ingest(hardwareToken(), event).andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("DUPLICATE"));

        list(owner, "").andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].type").value("HARDWARE_REVIEW_REMOVED"))
                .andExpect(jsonPath("$.items[0].subjectId").value(product.toString()))
                .andExpect(jsonPath("$.items[0].actorId").isEmpty())
                .andExpect(jsonPath("$.items[0].hardware.productName").value("Fixture GPU"))
                .andExpect(jsonPath("$.items[0].hardware.dealTitle").doesNotExist())
                .andExpect(jsonPath("$.items[0].community").doesNotExist());
    }

    @Test
    void twoRemovalsOfTheSameTargetStaySeparateNotifications() throws Exception {
        ingest(hardwareToken(), reviewRemoved()).andExpect(status().isOk());
        ingest(hardwareToken(), reviewRemoved()).andExpect(status().isOk());

        unreadCount(owner).andExpect(jsonPath("$.count").value(2));
    }

    @Test
    void aRemovedDealPostTargetsTheDealList() throws Exception {
        ingest(hardwareToken(), envelope(Map.of("targetType", "DEAL_POST", "targetId", content.toString(),
                "ownerId", owner.toString(), "dealTitle", "Fixture deal"))).andExpect(status().isOk());

        list(owner, "").andExpect(jsonPath("$.items[0].type").value("DEAL_POST_REMOVED"))
                .andExpect(jsonPath("$.items[0].subjectId").value(content.toString()))
                .andExpect(jsonPath("$.items[0].hardware.dealTitle").value("Fixture deal"));
    }

    @Test
    void anInvalidPayloadOrForeignTokenIsRejected() throws Exception {
        ingest(hardwareToken(), envelope(Map.of("targetType", "HARDWARE_REVIEW", "targetId", content.toString(),
                "ownerId", owner.toString()))).andExpect(status().isBadRequest());
        ingest(ingestToken(), reviewRemoved()).andExpect(status().isForbidden());

        list(owner, "").andExpect(jsonPath("$.items.length()").value(0));
    }
}
