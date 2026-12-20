package com.ltz.hardware.infrastructure.client;

import com.ltz.hardware.domain.enums.HardwareDeliveryResult;
import com.ltz.hardware.domain.enums.HardwareModerationEventType;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class HardwareModerationEventClientTest {
    private final HardwareServiceTokenClient tokens = mock(HardwareServiceTokenClient.class);
    private final HardwareHttpClient http = mock(HardwareHttpClient.class);
    private final HardwareClientProperties properties = new HardwareClientProperties(URI.create("http://user"),
            URI.create("http://performance"), URI.create("http://admin"), URI.create("http://notification"),
            "synthetic-hardware-client-credential");
    private final HardwareModerationEventClient client =
            new HardwareModerationEventClient(properties, tokens, http, JsonMapper.builder().build());

    private void reply(int status, String body) {
        when(http.deliver(any(), any(), any())).thenReturn(new HardwareHttpClient.EventReply(status,
                status / 100 == 2, body.getBytes(StandardCharsets.UTF_8)));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "200|{\"outcome\":\"PROCESSED\"}|DELIVERED", "200|{\"outcome\":\"DUPLICATE\"}|DELIVERED",
        "200|{\"outcome\":\"IGNORED\"}|IGNORED", "400|''|REJECTED", "422|''|REJECTED", "403|''|RETRY",
        "503|''|RETRY", "200|not-json|RETRY"})
    void responsesDecideWhetherTheEventIsDone(int status, String body, HardwareDeliveryResult expected) {
        reply(status, body);
        assertThat(client.deliver(HardwareModerationEventType.CONTENT_REPORTED, "{}")).isEqualTo(expected);
    }

    @Test
    void removalNoticesGoToNotificationWithItsOwnAudience() {
        when(tokens.ingestToken("notification-service")).thenReturn("Bearer synthetic");
        reply(204, "");
        assertThat(client.deliver(HardwareModerationEventType.CONTENT_REMOVED, "{}"))
                .isEqualTo(HardwareDeliveryResult.DELIVERED);
        verify(http).deliver(eq(URI.create("http://notification/internal/events")), any(), eq("Bearer synthetic"));
    }

    @Test
    void tokenFailuresDeferWithoutContactingTheConsumer() {
        when(tokens.ingestToken("admin-service")).thenThrow(new IllegalStateException("synthetic"));
        assertThat(client.deliver(HardwareModerationEventType.DECISION_APPLIED, "{}"))
                .isEqualTo(HardwareDeliveryResult.DEFERRED);
        verifyNoInteractions(http);
    }
}
