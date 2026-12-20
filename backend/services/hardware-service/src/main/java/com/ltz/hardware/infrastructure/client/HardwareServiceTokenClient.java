package com.ltz.hardware.infrastructure.client;

import com.ltz.hardware.infrastructure.security.HardwareAuthProperties;
import com.ltz.hardware.infrastructure.client.dto.request.HardwareServiceTokenRequest;
import java.util.Arrays;
import java.util.UUID;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Auth client-credentials: her çağrıda yeni token; token/credential loglanmaz veya saklanmaz. */
@Component
@EnableConfigurationProperties(HardwareClientProperties.class)
public class HardwareServiceTokenClient {
    /** Beklenen en kısa/en uzun token ömrü (sn); Auth servis token'ları kısa ömürlüdür. */
    private static final long MIN_TOKEN_TTL_SECONDS = 1;
    private static final long MAX_TOKEN_TTL_SECONDS = 60;
    /** Yanıttaki token için üst sınır (16 KiB); bozuk veya kötü niyetli yanıtlara karşı. */
    private static final int MAX_TOKEN_LENGTH = 16 * 1024;
    private static final String CLIENT_ID = "hardware-service";
    private final HardwareClientProperties properties;
    private final HardwareAuthProperties auth;
    private final HardwareHttpClient http;
    private final ObjectMapper mapper;

    public HardwareServiceTokenClient(HardwareClientProperties properties, HardwareAuthProperties auth,
            HardwareHttpClient http, ObjectMapper mapper) {
        this.properties = properties;
        this.auth = auth;
        this.http = http;
        this.mapper = mapper;
    }

    /** User servisinin gizlilik kararı uç noktası için hesaba bağlı olmayan token. */
    String userToken() { return issue("user-service", "privacy:read", null); }

    /** Performance servisinin cihaz doğrulama uç noktası için hesaba bağlı token. */
    String deviceVerificationToken(UUID accountId) {
        return performanceToken(accountId, "devices:verify");
    }

    /** Performance servisinin özet okuma uç noktası için hesaba bağlı token. */
    String summaryToken(UUID accountId) { return performanceToken(accountId, "summary:read"); }

    /** Alıcı servisin {@code /internal/events} ucu için hesaba bağlı olmayan token. */
    String ingestToken(String audience) { return issue(audience, "events:ingest", null); }

    /** Performance token'ı daima bir hesaba bağlanır. */
    private String performanceToken(UUID accountId, String scope) {
        if (accountId == null) throw new IllegalArgumentException("Hesap bağlantısı gerekli");
        return issue("performance-service", scope, accountId);
    }

    /**
     * Auth'tan ({@code POST /internal/v1/service-tokens}) hedef servis ve kapsam için kısa ömürlü
     * token alır. Yanıt doğrulanır: tür {@code Bearer}, token boşluksuz ve ≤16 KiB, süre 1-60 sn,
     * istenen kapsam yanıttaki kapsamlar arasında olmalıdır.
     */
    private String issue(String audience, String scope, UUID accountId) {
        if (!properties.configured()) throw new IllegalStateException("Hardware servis kimlik bilgisi tanımlı değil");
        var request = new HardwareServiceTokenRequest(CLIENT_ID, properties.clientSecret(), audience, accountId);
        JsonNode reply = mapper.readTree(http.post(auth.serviceUrl().resolve("/internal/v1/service-tokens"), request, null));
        String token = text(reply, "accessToken");
        JsonNode expires = reply == null ? null : reply.get("expiresIn");
        boolean valid = "Bearer".equals(text(reply, "tokenType")) && !token.isBlank() && token.length() <= MAX_TOKEN_LENGTH
                && token.chars().noneMatch(Character::isWhitespace)
                && expires != null && expires.isIntegralNumber()
                && expires.asLong() >= MIN_TOKEN_TTL_SECONDS && expires.asLong() <= MAX_TOKEN_TTL_SECONDS
                && Arrays.asList(text(reply, "scope").split(" +")).contains(scope);
        if (!valid) throw new IllegalArgumentException("Servis jetonu yanıtı geçersiz");
        return "Bearer " + token;
    }

    private static String text(JsonNode node, String name) {
        JsonNode value = node == null ? null : node.get(name);
        return value != null && value.isString() ? value.asString() : "";
    }
}
