package com.ltz.social.infrastructure.client;

import java.util.Set;

import org.springframework.web.client.RestClient;

import com.ltz.social.application.port.ServiceTokenPort;
import com.ltz.social.infrastructure.config.ServiceClientProperties;

import tools.jackson.databind.ObjectMapper;

/**
 * Arkadaşlık bildirim olaylarını notification-service'in {@code POST /internal/events} ucuna iletir (SOC-13; Auth:
 * social-service → notification-service, {@code events:ingest}). Gönderim kuralları {@link
 * ServiceEventPublisher}'dadır.
 */
public class NotificationEventPublisher extends ServiceEventPublisher {

    static final String NOTIFICATION_AUDIENCE = "notification-service";

    static final Set<String> NOTIFICATION_EVENT_TYPES = Set.of("FriendRequestSent", "FriendRequestAccepted");

    public NotificationEventPublisher(RestClient.Builder builder, ServiceTokenPort serviceTokens,
                                      ObjectMapper objectMapper, ServiceClientProperties properties) {
        super(builder, serviceTokens, objectMapper, properties.notificationServiceUrl(), NOTIFICATION_AUDIENCE,
                NOTIFICATION_EVENT_TYPES);
    }
}
