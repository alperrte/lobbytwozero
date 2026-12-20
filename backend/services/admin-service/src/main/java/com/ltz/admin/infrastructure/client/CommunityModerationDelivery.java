package com.ltz.admin.infrastructure.client;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.ltz.admin.domain.enums.DeliveryFailure;
import com.ltz.admin.domain.enums.EventOutcome;
import com.ltz.admin.domain.enums.ModerationSource;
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
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Bekleyen moderasyon kararlarını vakayı açan servise ({@code community-service} ya da {@code hardware-service})
 * teslim eder. Adres, token hedef kitlesi ve olay yükü üretici servise göre seçilir. Geçici hatalar (ağ, token,
 * 5xx, diğer 4xx) artan beklemeyle yeniden denenir; hardware'ın 422 iş kuralı reddi kalıcıdır ve karar hemen nedeniyle
 * FAILED olur.
 */
@Component
@EnableScheduling
public class CommunityModerationDelivery {
    private static final Logger LOG = LoggerFactory.getLogger(CommunityModerationDelivery.class);
    private static final String PRODUCER = "admin-service";
    private static final int UNPROCESSABLE_ENTITY = 422;
    private final ModerationDeliveryStore deliveries;
    private final RestClient auth;
    private final Map<String, Destination> destinations;
    private final String secret;
    private Instant lastMissingSecretWarning = Instant.MIN;

    public CommunityModerationDelivery(ModerationDeliveryStore deliveries, RestClient.Builder builder,
            @Value("${ltz.admin.auth.url}") String authUrl, @Value("${ltz.admin.community.url}") String communityUrl,
            @Value("${ltz.admin.hardware.url}") String hardwareUrl,
            @Value("${ltz.admin.auth.client-secret:}") String secret, Environment environment) {
        this.deliveries = deliveries;
        this.auth = builder.clone().baseUrl(authUrl).build();
        this.destinations = Map.of(
                ModerationSource.COMMUNITY.service(), new Destination(builder.clone().baseUrl(communityUrl).build(),
                        pending -> new Payload(pending.targetType(), pending.targetId(), pending.action()), false),
                ModerationSource.HARDWARE.service(), new Destination(builder.clone().baseUrl(hardwareUrl).build(),
                        pending -> new HardwarePayload(pending.targetType(), pending.targetId(), pending.action(),
                                pending.createdAt()), true));
        this.secret = secret;
        if (secret.isBlank()) {
            if (environment.acceptsProfiles(Profiles.of("prod", "production"))) {
                throw new IllegalStateException(
                        "AUTH_ADMIN_SERVICE_CLIENT_SECRET is required: moderation decisions cannot be delivered without it");
            }
            LOG.warn("AUTH_ADMIN_SERVICE_CLIENT_SECRET is empty: moderation decisions are queued but never delivered");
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
        Destination destination = destinations.get(pending.sourceService());
        try {
            var token = auth.post().uri("/internal/v1/service-tokens")
                    .body(new TokenRequest(PRODUCER, secret, pending.sourceService()))
                    .retrieve().body(TokenResponse.class);
            if (token == null || token.accessToken() == null || token.accessToken().isBlank()) {
                deliveries.defer(pending);
                return;
            }
            EventResponse response;
            try {
                response = destination.client().post().uri("/internal/events")
                        .headers(headers -> headers.setBearerAuth(token.accessToken()))
                        .body(new Event(pending.id(), "ModerationActionTaken", 1, pending.createdAt(),
                                PRODUCER, pending.targetId(), destination.payload().apply(pending)))
                        .retrieve().body(EventResponse.class);
            } catch (HttpClientErrorException failure) {
                // Yalnız hedefin karar yanıtındaki 422 kalıcıdır; token ve diğer 4xx hataları geçici sayılır.
                if (destination.permanentRejections() && failure.getStatusCode().value() == UNPROCESSABLE_ENTITY) {
                    deliveries.reject(pending, rejection(failure));
                    return;
                }
                throw failure;
            }
            if (response != null && pending.id().equals(response.eventId()) && accepted(response.outcome())) {
                deliveries.applied(pending);
            } else {
                deliveries.defer(pending);
            }
        } catch (RestClientException failure) {
            deliveries.defer(pending);
            LOG.warn("Moderation delivery to {} deferred for decision {} ({})",
                    pending.sourceService(), pending.id(), failure.getClass().getSimpleName());
        }
    }

    /**
     * 422 yanıtındaki ProblemDetail {@code code} değerini kalıcı hata nedenine çevirir. Bilinen kod kendi nedenine,
     * okunamayan ya da tanınmayan kod {@link DeliveryFailure#TARGET_REJECTED} olur.
     */
    private static DeliveryFailure rejection(HttpClientErrorException failure) {
        try {
            Problem problem = failure.getResponseBodyAs(Problem.class);
            if (problem != null && DeliveryFailure.HARDWARE_PRODUCT_INACTIVE.name().equals(problem.code())) {
                return DeliveryFailure.HARDWARE_PRODUCT_INACTIVE;
            }
        } catch (RestClientException unreadable) {
            LOG.debug("Rejection body could not be read", unreadable);
        }
        return DeliveryFailure.TARGET_REJECTED;
    }

    private static boolean accepted(String outcome) {
        return EventOutcome.PROCESSED.name().equals(outcome) || EventOutcome.DUPLICATE.name().equals(outcome);
    }

    /**
     * Hedef servisin istemcisi ve karar yükü. {@code permanentRejections} açıksa hedefin 422 yanıtı kalıcı iş kuralı
     * reddi sayılır ve karar yeniden denenmez; kapalıysa (community) tüm hatalar eskisi gibi yeniden denenir.
     */
    private record Destination(RestClient client, Function<Pending, Object> payload, boolean permanentRejections) { }
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Problem(String code) { }
    record TokenRequest(String clientId, String clientSecret, String audience) {
        @Override public String toString() { return "Service token request"; }
    }
    @JsonIgnoreProperties(ignoreUnknown = true)
    record TokenResponse(String accessToken) {
        @Override public String toString() { return "Service token response"; }
    }
    record EventResponse(UUID eventId, String outcome) { }
    record Payload(String targetType, UUID targetId, String action) { }
    record HardwarePayload(String targetType, UUID targetId, String action, Instant decidedAt) { }
    record Event(UUID eventId, String eventType, int eventVersion, Instant occurredAt, String producer,
                 UUID aggregateId, Object payload) { }
}
