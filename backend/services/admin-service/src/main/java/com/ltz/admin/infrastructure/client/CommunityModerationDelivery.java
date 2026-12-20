package com.ltz.admin.infrastructure.client;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.ltz.admin.infrastructure.persistence.ModerationDeliveryStore;
import com.ltz.admin.infrastructure.persistence.ModerationDeliveryStore.Pending;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
@EnableScheduling
public class CommunityModerationDelivery {
    private static final Logger LOG = LoggerFactory.getLogger(CommunityModerationDelivery.class);
    private final ModerationDeliveryStore deliveries;
    private final RestClient auth;
    private final RestClient community;
    private final String secret;
    private Instant lastMissingSecretWarning = Instant.MIN;

    public CommunityModerationDelivery(ModerationDeliveryStore deliveries, RestClient.Builder builder,
            @Value("${ltz.admin.auth.url}") String authUrl, @Value("${ltz.admin.community.url}") String communityUrl,
            @Value("${ltz.admin.auth.client-secret:}") String secret, Environment environment) {
        this.deliveries = deliveries;
        this.auth = builder.clone().baseUrl(authUrl).build();
        this.community = builder.clone().baseUrl(communityUrl).build();
        this.secret = secret;
        if (secret.isBlank()) {
            if (environment.acceptsProfiles(Profiles.of("prod", "production"))) {
                throw new IllegalStateException(
                        "AUTH_ADMIN_SERVICE_CLIENT_SECRET is required: moderation decisions cannot reach Community without it");
            }
            LOG.warn("AUTH_ADMIN_SERVICE_CLIENT_SECRET is empty: moderation decisions are queued but never delivered to Community");
        }
    }

    @Scheduled(fixedDelayString = "${ltz.admin.moderation.delivery-delay:PT5S}")
    public void deliverNext() {
        if (secret.isBlank()) {
            warnMissingSecret();
            return;
        }
        deliveries.claim().ifPresent(this::deliver);
    }

    /** Sır boşken kuyruktaki karar sessizce beklemesin: bekleyen karar varsa en çok 10 dakikada bir uyarı yazılır. */
    private void warnMissingSecret() {
        Instant now = Instant.now();
        if (Duration.between(lastMissingSecretWarning, now).compareTo(Duration.ofMinutes(10)) >= 0
                && deliveries.hasDue()) {
            lastMissingSecretWarning = now;
            LOG.warn("Moderation decisions are waiting but AUTH_ADMIN_SERVICE_CLIENT_SECRET is empty; nothing is delivered");
        }
    }

    private void deliver(Pending pending) {
        try {
            var token = auth.post().uri("/internal/v1/service-tokens")
                    .body(new TokenRequest("admin-service", secret, "community-service"))
                    .retrieve().body(TokenResponse.class);
            if (token == null || token.accessToken() == null || token.accessToken().isBlank()) {
                deliveries.defer(pending);
                return;
            }
            var response = community.post().uri("/internal/events")
                    .headers(headers -> headers.setBearerAuth(token.accessToken()))
                    .body(new Event(pending.id(), "ModerationActionTaken", 1, pending.createdAt(),
                            "admin-service", pending.targetId(),
                            new Payload(pending.targetType(), pending.targetId(), pending.action())))
                    .retrieve().body(EventResponse.class);
            if (response != null && pending.id().equals(response.eventId())
                    && ("PROCESSED".equals(response.outcome()) || "DUPLICATE".equals(response.outcome()))) {
                deliveries.applied(pending);
            } else {
                deliveries.defer(pending);
            }
        } catch (RestClientException failure) {
            deliveries.defer(pending);
            LOG.warn("Community moderation delivery deferred for decision {} ({})",
                    pending.id(), failure.getClass().getSimpleName());
        }
    }

    record TokenRequest(String clientId, String clientSecret, String audience) {
        @Override public String toString() { return "Service token request"; }
    }
    @JsonIgnoreProperties(ignoreUnknown = true)
    record TokenResponse(String accessToken) {
        @Override public String toString() { return "Service token response"; }
    }
    record EventResponse(UUID eventId, String outcome) { }
    record Payload(String targetType, UUID targetId, String action) { }
    record Event(UUID eventId, String eventType, int eventVersion, Instant occurredAt, String producer,
                 UUID aggregateId, Payload payload) { }
}
