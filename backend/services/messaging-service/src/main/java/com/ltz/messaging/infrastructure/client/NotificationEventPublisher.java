package com.ltz.messaging.infrastructure.client;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.ltz.messaging.application.port.EventDeliveryException;
import com.ltz.messaging.application.port.EventEnvelope;
import com.ltz.messaging.application.port.EventPublisherPort;
import com.ltz.messaging.application.port.ServiceTokenPort;
import com.ltz.messaging.application.port.ServiceTokenUnavailableException;
import com.ltz.messaging.domain.event.MessageSentEvent;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * {@code MessageSent} olaylarını notification-service'in {@code POST /internal/events} ucuna iletir (MSG-16; ekip
 * standardı docs/architecture.md §6.2, user/community alıcılarıyla aynı zarf). Her çağrı Auth'tan alınan
 * {@code aud=notification-service} 60 sn'lik servis token'ıyla yapılır ({@code scope=events:ingest},
 * {@code sub=svc:messaging-service}). Zaman aşımı ve yönlendirme ayarları {@code spring.http.clients.*} ile gelir;
 * yeniden deneme relay'dedir. Loglara/iletilere token, gizli anahtar, yük ya da yanıt gövdesi yazılmaz.
 */
public class NotificationEventPublisher implements EventPublisherPort {

    static final String AUDIENCE = "notification-service";
    static final String EVENTS_PATH = "/internal/events";
    private static final Set<String> EVENT_TYPES = Set.of(MessageSentEvent.EVENT_TYPE);

    /** Tüketicinin beklediği zarf; {@code payload} iç içe JSON nesnesidir. */
    record OutboundEvent(UUID eventId, String eventType, int eventVersion, Instant occurredAt, String producer,
                         UUID aggregateId, JsonNode payload) {
    }

    private final RestClient restClient;
    private final ServiceTokenPort serviceTokens;
    private final ObjectMapper objectMapper;

    public NotificationEventPublisher(RestClient.Builder builder, ServiceTokenPort serviceTokens,
                                      ObjectMapper objectMapper, String baseUrl) {
        this.restClient = builder.clone().baseUrl(baseUrl).build();
        this.serviceTokens = serviceTokens;
        this.objectMapper = objectMapper;
    }

    /** Gizli anahtar yoksa hiçbir olay denenmez; deneme hakkı yanmaz. */
    @Override
    public boolean isReady() {
        return serviceTokens.isConfigured();
    }

    @Override
    public void publish(EventEnvelope envelope) {
        if (!EVENT_TYPES.contains(envelope.eventType())) {
            throw new EventDeliveryException("No delivery target for this event type");
        }
        OutboundEvent body = toBody(envelope);
        send(body, serviceToken());
    }

    /** notification-service için Auth'tan servis token'ı. */
    private String serviceToken() {
        try {
            return serviceTokens.tokenFor(AUDIENCE);
        } catch (ServiceTokenUnavailableException exception) {
            throw new EventDeliveryException("Service token is unavailable", exception);
        }
    }

    /** Olayı POST eder; 2xx gelmezse teslim edilmemiş sayılır. */
    private void send(OutboundEvent body, String token) {
        try {
            var response = restClient.post()
                    .uri(EVENTS_PATH)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            // Yönlendirme izlenmez; 2xx dışındaki her yanıt (3xx dahil) teslim sayılmaz.
            if (!response.getStatusCode().is2xxSuccessful()) {
                throw new EventDeliveryException(AUDIENCE + " answered with HTTP " + response.getStatusCode().value());
            }
        } catch (RestClientException exception) {
            throw new EventDeliveryException(AUDIENCE + " delivery failed: " + exception.getClass().getSimpleName(),
                    exception);
        }
    }

    private OutboundEvent toBody(EventEnvelope envelope) {
        try {
            return new OutboundEvent(envelope.eventId(), envelope.eventType(), envelope.eventVersion(),
                    envelope.occurredAt(), envelope.producer(), envelope.aggregateId(),
                    objectMapper.readTree(envelope.payload()));
        } catch (JacksonException exception) {
            throw new EventDeliveryException("Event payload is not valid JSON", exception);
        }
    }
}
