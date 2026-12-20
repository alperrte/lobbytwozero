package com.ltz.admin.infrastructure.client;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.ltz.admin.infrastructure.persistence.ModerationDeliveryStore;
import com.ltz.admin.infrastructure.persistence.ModerationDeliveryStore.Pending;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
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
 * Moderasyon kararlarını kaynağına teslim eder: Community vakası community-service'e, Content vakası (V164: haber ve haber
 * yorumu) content-service'e {@code ModerationActionTaken} olarak gider. Her çağrı yalnız alıcıya bağlı ({@code aud}) servis
 * token'ıyla yapılır.
 */
@Component
@EnableScheduling
public class CommunityModerationDelivery {
    static final String CONTENT_DEFAULT_URL = "http://content-service:8080";
    private static final Logger LOG = LoggerFactory.getLogger(CommunityModerationDelivery.class);
    private final ModerationDeliveryStore deliveries;
    private final RestClient auth;
    private final RestClient community;
    private final RestClient content;
    private final String secret;
    private Instant lastMissingSecretWarning = Instant.MIN;

    public CommunityModerationDelivery(ModerationDeliveryStore deliveries, RestClient.Builder builder, String authUrl,
            String communityUrl, String secret, Environment environment) {
        this(deliveries, builder, authUrl, communityUrl, CONTENT_DEFAULT_URL, secret, environment);
    }

    @Autowired
    public CommunityModerationDelivery(ModerationDeliveryStore deliveries, RestClient.Builder builder,
            @Value("${ltz.admin.auth.url}") String authUrl, @Value("${ltz.admin.community.url}") String communityUrl,
            @Value("${ltz.admin.content.url:" + CONTENT_DEFAULT_URL + "}") String contentUrl,
            @Value("${ltz.admin.auth.client-secret:}") String secret, Environment environment) {
        this.deliveries = deliveries;
        this.auth = builder.clone().baseUrl(authUrl).build();
        this.community = builder.clone().baseUrl(communityUrl).build();
        this.content = builder.clone().baseUrl(contentUrl).build();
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
        boolean toContent = "content-service".equals(pending.sourceService());
        try {
            var token = auth.post().uri("/internal/v1/service-tokens")
                    .body(new TokenRequest("admin-service", secret, toContent ? "content-service" : "community-service"))
                    .retrieve().body(TokenResponse.class);
            if (token == null || token.accessToken() == null || token.accessToken().isBlank()) {
                deliveries.defer(pending);
                return;
            }
            Object payload = toContent ? contentPayload(pending)
                    : new Payload(pending.targetType(), pending.targetId(), pending.action());
            var response = (toContent ? content : community).post().uri("/internal/events")
                    .headers(headers -> headers.setBearerAuth(token.accessToken()))
                    .body(new Event(pending.id(), "ModerationActionTaken", 1, pending.createdAt(),
                            "admin-service", pending.targetId(), payload))
                    .retrieve().body(EventResponse.class);
            if (acknowledged(pending, response)) {
                deliveries.applied(pending);
            } else {
                deliveries.defer(pending);
            }
        } catch (HttpClientErrorException rejected) {
            if (toContent && permanentlyRejected(rejected.getStatusCode().value())) {
                deliveries.reject(pending);
            } else {
                deliveries.defer(pending);
            }
            LOG.warn("Moderation delivery to {} failed for decision {} (HTTP {})", pending.sourceService(), pending.id(),
                    rejected.getStatusCode().value());
        } catch (RestClientException failure) {
            deliveries.defer(pending);
            LOG.warn("Moderation delivery to {} deferred for decision {} ({})", pending.sourceService(),
                    pending.id(), failure.getClass().getSimpleName());
        }
    }

    /** Alıcı yalnız bu olayı işlediğini (ya da daha önce işlediğini) bildirirse karar uygulanmış sayılır. */
    private static boolean acknowledged(Pending pending, EventResponse response) {
        return response != null && pending.id().equals(response.eventId())
                && ("PROCESSED".equals(response.outcome()) || "DUPLICATE".equals(response.outcome()));
    }

    /** Content kararı kalıcı olarak reddederse (400/403/422) yeniden denemek işe yaramaz; vaka yeni karar alır. */
    private static boolean permanentlyRejected(int status) {
        return status != 429 && status != 401;
    }

    /**
     * Content sözleşmesi (docs/api.md → CONTENT → İç olay girişi): hedef {@code CONTENT} (haber) ya da {@code NEWS_COMMENT};
     * eylem {@code REMOVE} | {@code RESTORE} | {@code DISMISS}; karar veren, rolü ve gerekçe zorunludur.
     */
    private static ContentPayload contentPayload(Pending pending) {
        String targetType = "NEWS".equals(pending.targetType()) ? "CONTENT" : pending.targetType();
        String action = "HIDE".equals(pending.action()) ? "REMOVE" : pending.action();
        return new ContentPayload(targetType, pending.targetId(), action, pending.actorId(), pending.actorRole(),
                pending.reason());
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
    record ContentPayload(String targetType, UUID targetId, String action, UUID moderatorId, String moderatorRole,
                          String reason) { }
    record Event(UUID eventId, String eventType, int eventVersion, Instant occurredAt, String producer,
                 UUID aggregateId, Object payload) { }
}
