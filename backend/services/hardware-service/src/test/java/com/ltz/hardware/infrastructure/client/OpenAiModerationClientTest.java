package com.ltz.hardware.infrastructure.client;

import com.ltz.hardware.domain.enums.HardwareInvalidImageReason;
import com.ltz.hardware.domain.exception.HardwareInvalidImageException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.match.MockRestRequestMatchers;
import org.springframework.test.web.client.response.MockRestResponseCreators;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OpenAiModerationClientTest {
    private static final String CLEAN = """
            {"results":[{"categories":{"sexual":false,"violence":true,"violence/graphic":false,"self-harm":false}}]}
            """;
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final OpenAiModerationClient client = new OpenAiModerationClient(true,
            UUID.randomUUID().toString(), builder.build());

    @Test
    void disabledSkipsRequestAndMissingKeyFailsClosed() {
        new OpenAiModerationClient(false, "", 5000, builder).check("image/png", new byte[1]);
        var missing = new OpenAiModerationClient(true, "", 5000, builder);
        assertEquals(HardwareInvalidImageReason.UNAVAILABLE, assertThrows(HardwareInvalidImageException.class,
                () -> missing.check("image/png", new byte[1])).getReason());
    }

    @Test
    void allowsNonGraphicGameViolence() {
        respond(CLEAN);
        client.check("image/png", new byte[1]);
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {"sexual", "violence/graphic", "self-harm"})
    void rejectsFlaggedCategory(String category) {
        respond(CLEAN.replace(category + "\":false", category + "\":true"));
        expectFailure(HardwareInvalidImageReason.REJECTED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "invalid", "", "{\"results\":[{\"categories\":{}}]}"})
    void failsClosedOnInvalidResponse(String body) {
        respond(body);
        expectFailure(HardwareInvalidImageReason.UNAVAILABLE);
    }

    @Test
    void failsClosedOnProviderError() {
        server.expect(MockRestRequestMatchers.requestTo(OpenAiModerationClient.URL))
                .andRespond(MockRestResponseCreators.withServerError());
        expectFailure(HardwareInvalidImageReason.UNAVAILABLE);
    }

    private void respond(String body) {
        server.expect(MockRestRequestMatchers.requestTo(OpenAiModerationClient.URL))
                .andRespond(MockRestResponseCreators.withSuccess(body, MediaType.APPLICATION_JSON));
    }

    private void expectFailure(HardwareInvalidImageReason reason) {
        assertEquals(reason, assertThrows(HardwareInvalidImageException.class,
                () -> client.check("image/png", new byte[1])).getReason());
        server.verify();
    }
}
