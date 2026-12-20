package com.ltz.hardware.infrastructure.client;

import com.ltz.hardware.domain.enums.HardwareDeliveryResult;
import com.ltz.hardware.domain.enums.HardwareModerationEventType;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Olay zarfını alıcının {@code /internal/events} ucuna servis token'ıyla gönderir: kaldırma olayı
 * Notification'a, diğerleri yönetim servisine gider.
 */
@Component
@RequiredArgsConstructor
public class HardwareModerationEventClient {
    private static final String ADMIN_AUDIENCE = "admin-service";
    private static final String NOTIFICATION_AUDIENCE = "notification-service";
    private static final String IGNORED_OUTCOME = "IGNORED";
    /** Aynı gövdeyle yinelense de sonucu değişmeyecek yanıtlar. */
    private static final Set<Integer> PERMANENT_STATUSES = Set.of(400, 422);
    private final HardwareClientProperties properties;
    private final HardwareServiceTokenClient tokens;
    private final HardwareHttpClient http;
    private final ObjectMapper mapper;

    public boolean configured() { return properties.configured(); }

    /** Tek teslim denemesi; hata fırlatmak yerine sonucu döndürür. */
    public HardwareDeliveryResult deliver(HardwareModerationEventType type, String envelope) {
        boolean notification = type == HardwareModerationEventType.CONTENT_REMOVED;
        String authorization;
        try {
            authorization = tokens.ingestToken(notification ? NOTIFICATION_AUDIENCE : ADMIN_AUDIENCE);
        } catch (RuntimeException _) {
            return HardwareDeliveryResult.DEFERRED;
        }
        try {
            var reply = http.deliver(notification ? properties.notificationEvents() : properties.adminEvents(),
                    envelope.getBytes(StandardCharsets.UTF_8), authorization);
            if (!reply.successful()) {
                return PERMANENT_STATUSES.contains(reply.status()) ? HardwareDeliveryResult.REJECTED
                        : HardwareDeliveryResult.RETRY;
            }
            return ignored(reply.body()) ? HardwareDeliveryResult.IGNORED : HardwareDeliveryResult.DELIVERED;
        } catch (RuntimeException _) {
            return HardwareDeliveryResult.RETRY;
        }
    }

    /** Gövdesiz başarılı yanıt teslim sayılır. */
    private boolean ignored(byte[] body) {
        if (body.length == 0) return false;
        var outcome = mapper.readTree(body).get("outcome");
        return outcome != null && outcome.isString() && IGNORED_OUTCOME.equals(outcome.asString());
    }
}
