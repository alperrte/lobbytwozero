package com.ltz.hardware.domain.event;

import com.ltz.hardware.domain.enums.HardwareModerationTargetType;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HardwareModerationEventTest {
    private final UUID source = UUID.randomUUID();
    private final UUID target = UUID.randomUUID();

    @Test
    void reportEventsAreDeterministicAndCarryTheReportTime() {
        var reportedAt = Instant.parse("2026-12-01T10:00:00Z");
        var payload = new HardwareModerationEvent.Reported(source, HardwareModerationTargetType.DEAL_POST, target,
                UUID.randomUUID(), UUID.randomUUID(), "SPAM", null, reportedAt);
        var event = HardwareModerationEvent.reported(payload);
        assertThat(event.eventId())
                .isEqualTo(UUID.nameUUIDFromBytes(("ContentReported:" + source).getBytes(StandardCharsets.UTF_8)))
                .isEqualTo(HardwareModerationEvent.reported(payload).eventId());
        assertThat(event.eventType()).isEqualTo("ContentReported");
        assertThat(event.producer()).isEqualTo("hardware-service");
        assertThat(event.aggregateId()).isEqualTo(target);
        assertThat(event.occurredAt()).isEqualTo(reportedAt);
    }

    @Test
    void removalIdsDependOnTheDecisionOnly() {
        var payload = new HardwareModerationEvent.DealRemoved(HardwareModerationTargetType.DEAL_POST, target,
                UUID.randomUUID(), "Title");
        assertThat(HardwareModerationEvent.removed(source, payload).eventId())
                .isEqualTo(HardwareModerationEvent.removed(source, payload).eventId())
                .isEqualTo(UUID.nameUUIDFromBytes(("ContentRemoved:" + source).getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void incompleteAdminDecisionsAreRejected() {
        assertThatThrownBy(() -> new HardwareModerationEvent.ActionTaken(HardwareModerationTargetType.DEAL_POST,
                target, null, Instant.now())).isInstanceOf(NullPointerException.class);
    }
}
