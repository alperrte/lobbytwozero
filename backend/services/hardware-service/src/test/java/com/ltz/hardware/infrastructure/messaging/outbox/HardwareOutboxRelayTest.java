package com.ltz.hardware.infrastructure.messaging.outbox;

import com.ltz.hardware.domain.enums.HardwareDeliveryResult;
import com.ltz.hardware.domain.enums.HardwareModerationEventType;
import com.ltz.hardware.infrastructure.client.HardwareModerationEventClient;
import com.ltz.hardware.infrastructure.config.HardwareOutboxProperties;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import tools.jackson.databind.json.JsonMapper;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HardwareOutboxRelayTest {
    private static final String ENVELOPE = "{\"payload\":{\"targetType\":\"DEAL_POST\"}}";
    private final HardwareOutboxDeliveryStore store = mock(HardwareOutboxDeliveryStore.class);
    private final HardwareModerationEventClient client = mock(HardwareModerationEventClient.class);
    private final HardwareOutboxProperties properties =
            new HardwareOutboxProperties(20, 3, Duration.ofSeconds(5), Duration.ofSeconds(60));
    private final HardwareOutboxRelay relay =
            new HardwareOutboxRelay(store, client, properties, JsonMapper.builder().build());
    private final UUID id = UUID.randomUUID();

    private void claimed(int attempts, String envelope) {
        when(client.configured()).thenReturn(true);
        when(store.claimDue(20, Duration.ofSeconds(60))).thenReturn(List.of(new HardwareOutboxDelivery(id,
                HardwareModerationEventType.CONTENT_REPORTED, attempts, Instant.now(), envelope)));
    }

    @Test
    void missingCredentialsLeaveTheQueueUntouched() {
        relay.dispatch();
        verify(store, never()).claimDue(20, Duration.ofSeconds(60));
    }

    @ParameterizedTest
    @EnumSource(value = HardwareDeliveryResult.class, names = {"DELIVERED", "IGNORED"})
    void acceptedEventsAreMarkedSent(HardwareDeliveryResult result) {
        claimed(0, ENVELOPE);
        when(client.deliver(HardwareModerationEventType.CONTENT_REPORTED, ENVELOPE)).thenReturn(result);
        relay.dispatch();
        verify(store).markSent(id);
    }

    @Test
    void transientFailuresRetryUntilTheAttemptLimit() {
        claimed(0, ENVELOPE);
        when(client.deliver(any(), any())).thenReturn(HardwareDeliveryResult.RETRY);
        relay.dispatch();
        verify(store).retry(eq(id), any());
        claimed(2, ENVELOPE);
        relay.dispatch();
        verify(store).markFailed(id);
    }

    @Test
    void rejectedEventsFailWithoutRetry() {
        claimed(0, ENVELOPE);
        when(client.deliver(any(), any())).thenReturn(HardwareDeliveryResult.REJECTED);
        relay.dispatch();
        verify(store).markFailed(id);
        verify(store, never()).retry(eq(id), any());
    }

    @Test
    void deferredEventsWaitForTheBackoff() {
        claimed(0, ENVELOPE);
        when(client.deliver(any(), any())).thenReturn(HardwareDeliveryResult.DEFERRED);
        relay.dispatch();
        verify(store).defer(eq(id), any());
    }

    @Test
    void transportErrorsRetryAndThenFail() {
        claimed(0, ENVELOPE);
        when(client.deliver(any(), any())).thenThrow(new IllegalStateException("down"));
        relay.dispatch();
        verify(store).retry(eq(id), any());
        claimed(2, ENVELOPE);
        relay.dispatch();
        verify(store).markFailed(id);
    }

    @Test
    void missingCredentialsWarnOnceWhileEventsWait() {
        when(store.hasDue()).thenReturn(true);
        relay.dispatch();
        relay.dispatch();
        verify(store, times(1)).hasDue();
    }

    @Test
    void legacyRowsWithoutALinkedReportAreNeverSent() {
        claimed(0, "{\"payload\":{\"reportId\":\"legacy\"}}");
        when(store.linkedReviewReport(id)).thenReturn(Optional.empty());
        relay.dispatch();
        verify(store).markUnrouted(id);
        verify(client, never()).deliver(any(), any());
    }
}
