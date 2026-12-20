package com.ltz.hardware.infrastructure.client;

import com.ltz.hardware.application.port.DealImageModeration;
import com.ltz.hardware.domain.enums.HardwareInvalidImageReason;
import com.ltz.hardware.domain.exception.HardwareInvalidImageException;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public final class OpenAiModerationClient implements DealImageModeration {
    static final String URL = "https://api.openai.com/v1/moderations";
    private static final int MAX_RESPONSE = 65536;
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final RestClient client;
    private final boolean enabled;
    private final String key;

    @Autowired
    public OpenAiModerationClient(@Value("${OPENAI_MODERATION_ENABLED:false}") boolean enabled,
            @Value("${OPENAI_MODERATION_API_KEY:}") String key,
            @Value("${OPENAI_MODERATION_TIMEOUT_MS:5000}") int timeout, RestClient.Builder builder) {
        this(enabled, key, buildClient(builder, timeout));
    }

    private static RestClient buildClient(RestClient.Builder builder, int timeout) {
        if (timeout <= 0 || timeout > 30000) throw new IllegalArgumentException("Geçersiz moderasyon zaman aşımı");
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(timeout);
        factory.setReadTimeout(timeout);
        return builder.requestFactory(factory).build();
    }

    OpenAiModerationClient(boolean enabled, String key, RestClient client) {
        this.client = client;
        this.enabled = enabled;
        this.key = key;
    }

    @Override
    public void check(String mimeType, byte[] content) {
        if (!enabled) return;
        if (key.isBlank()) throw unavailable();
        String url = "data:" + mimeType + ";base64," + Base64.getEncoder().encodeToString(content);
        var input = Map.of("type", "image_url", "image_url", Map.of("url", url));
        try {
            client.post().uri(URL).headers(headers -> headers.setBearerAuth(key))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("model", "omni-moderation-latest", "input", List.of(input)))
                    .exchange((request, response) -> {
                        if (response.getStatusCode().value() != 200) throw unavailable();
                        byte[] body = response.getBody().readNBytes(MAX_RESPONSE + 1);
                        if (body.length > MAX_RESPONSE) throw unavailable();
                        validate(JSON.readTree(body));
                        return null;
                    });
        } catch (RestClientException | JacksonException exception) {
            throw new HardwareInvalidImageException(HardwareInvalidImageReason.UNAVAILABLE, exception);
        }
    }

    private static void validate(JsonNode response) {
        JsonNode results = response.path("results");
        if (!results.isArray() || results.size() != 1) throw unavailable();
        JsonNode categories = results.path(0).path("categories");
        for (String name : List.of("sexual", "violence/graphic", "self-harm")) {
            JsonNode flag = categories.path(name);
            if (!flag.isBoolean()) throw unavailable();
            if (flag.booleanValue()) throw new HardwareInvalidImageException(HardwareInvalidImageReason.REJECTED);
        }
    }

    private static HardwareInvalidImageException unavailable() {
        return new HardwareInvalidImageException(HardwareInvalidImageReason.UNAVAILABLE);
    }
}
