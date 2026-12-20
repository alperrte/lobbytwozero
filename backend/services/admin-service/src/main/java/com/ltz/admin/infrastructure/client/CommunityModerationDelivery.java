package com.ltz.admin.infrastructure.client;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.IntPredicate;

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
 * Bekleyen moderasyon kararlarını vakayı açan servise ({@code community-service}, {@code content-service} ya da
 * {@code hardware-service}) {@code ModerationActionTaken} olarak teslim eder. Adres, token hedef kitlesi ({@code aud})
 * ve olay yükü üretici servise göre seçilir. Geçici hatalar (ağ, token, 5xx, kalıcı sayılmayan 4xx) artan beklemeyle
 * yeniden denenir. Kalıcı ret kuralı alıcıya göredir: Community hiçbir hatayı kalıcı saymaz; Content 401 ve 429
 * dışındaki 4xx yanıtını, Hardware yalnız 422 iş kuralı reddini kalıcı sayar ve karar hemen nedeniyle FAILED olur.
 */
@Component
@EnableScheduling
public class CommunityModerationDelivery {
    static final String CONTENT_DEFAULT_URL = "http://content-service:8080";
    private static final Logger LOG = LoggerFactory.getLogger(CommunityModerationDelivery.class);
    private static final String PRODUCER = "admin-service";
    private static final int UNAUTHORIZED = 401;
    private static final int UNPROCESSABLE_ENTITY = 422;
    private static final int TOO_MANY_REQUESTS = 429;
    private final ModerationDeliveryStore deliveries;
    private final RestClient auth;
    private final Map<String, Destination> destinations;
    private final String secret;
    private Instant lastMissingSecretWarning = Instant.MIN;

    public CommunityModerationDelivery(ModerationDeliveryStore deliveries, RestClient.Builder builder,
            @Value("${ltz.admin.auth.url}") String authUrl, @Value("${ltz.admin.community.url}") String communityUrl,
            @Value("${ltz.admin.hardware.url}") String hardwareUrl,
            @Value("${ltz.admin.content.url:" + CONTENT_DEFAULT_URL + "}") String contentUrl,
            @Value("${ltz.admin.auth.client-secret:}") String secret, Environment environment) {
        this.deliveries = deliveries;
        this.auth = builder.clone().baseUrl(authUrl).build();
        this.destinations = Map.of(
                ModerationSource.COMMUNITY.service(), new Destination(builder.clone().baseUrl(communityUrl).build(),
                        pending -> new Payload(pending.targetType(), pending.targetId(), pending.action()),
                        status -> false),
                ModerationSource.CONTENT.service(), new Destination(builder.clone().baseUrl(contentUrl).build(),
                        CommunityModerationDelivery::contentPayload, CommunityModerationDelivery::permanentlyRejected),
                ModerationSource.HARDWARE.service(), new Destination(builder.clone().baseUrl(hardwareUrl).build(),
                        pending -> new HardwarePayload(pending.targetType(), pending.targetId(), pending.action(),
                                pending.createdAt()), status -> status == UNPROCESSABLE_ENTITY));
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
        boolean toContent = ModerationSource.CONTENT.service().equals(pending.sourceService());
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
                // Hedefin karar yanıtı alıcının kalıcı ret kuralına uyarsa karar yeniden denenmez.
                if (destination.permanentRejection().test(failure.getStatusCode().value())) {
                    deliveries.reject(pending, rejection(failure));
                    LOG.warn("Moderation delivery to {} was rejected for decision {} (HTTP {})",
                            pending.sourceService(), pending.id(), failure.getStatusCode().value());
                    return;
                }
                throw failure;
            }
            if (acknowledged(pending, response)) {
                deliveries.applied(pending);
            } else {
                deliveries.defer(pending);
            }
        } catch (HttpClientErrorException rejected) {
            // Token aşaması ya da yeniden denenecek karar yanıtı. Content kararı token aşamasında da kalıcı reddedilir
            // (mevcut Content davranışı); Community ve Hardware yeniden dener.
            if (toContent && permanentlyRejected(rejected.getStatusCode().value())) {
                deliveries.reject(pending, DeliveryFailure.TARGET_REJECTED);
            } else {
                deliveries.defer(pending);
            }
            LOG.warn("Moderation delivery to {} failed for decision {} (HTTP {})", pending.sourceService(), pending.id(),
                    rejected.getStatusCode().value());
        } catch (RestClientException failure) {
            deliveries.defer(pending);
            LOG.warn("Moderation delivery to {} deferred for decision {} ({})",
                    pending.sourceService(), pending.id(), failure.getClass().getSimpleName());
        }
    }

    /**
     * Kalıcı ret yanıtındaki ProblemDetail {@code code} değerini hata nedenine çevirir. Bilinen kod kendi nedenine,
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

    /** Alıcı yalnız bu olayı işlediğini (ya da daha önce işlediğini) bildirirse karar uygulanmış sayılır. */
    private static boolean acknowledged(Pending pending, EventResponse response) {
        return response != null && pending.id().equals(response.eventId())
                && (EventOutcome.PROCESSED.name().equals(response.outcome())
                        || EventOutcome.DUPLICATE.name().equals(response.outcome()));
    }

    /** Content kararı kalıcı olarak reddederse (400/403/422) yeniden denemek işe yaramaz; vaka yeni karar alır. */
    private static boolean permanentlyRejected(int status) {
        return status != TOO_MANY_REQUESTS && status != UNAUTHORIZED;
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

    /**
     * Hedef servisin istemcisi, karar yükü ve kalıcı ret kuralı. {@code permanentRejection} HTTP 4xx durum kodunu
     * kalıcı ret sayarsa karar yeniden denenmez; saymazsa hata eskisi gibi yeniden denenir.
     */
    private record Destination(RestClient client, Function<Pending, Object> payload, IntPredicate permanentRejection) { }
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
    record ContentPayload(String targetType, UUID targetId, String action, UUID moderatorId, String moderatorRole,
                          String reason) { }
    record Event(UUID eventId, String eventType, int eventVersion, Instant occurredAt, String producer,
                 UUID aggregateId, Object payload) { }
}
