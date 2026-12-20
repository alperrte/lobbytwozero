package com.ltz.content.infrastructure.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.ltz.content.application.port.EventDeliveryPort.Envelope;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Haber bildirimlerinin notification-service'e teslimi (2026-12-19). İstek yalnız notification-service'e bağlı ve yalnız
 * {@code events:ingest} kapsamlı servis token'ıyla gider; zarf alanları notification-service'in {@code InboundEventRequest}
 * alanlarıyla birebir aynıdır (alıcı bilinmeyen alanı reddeder). Token yoksa hiç istek yapılmaz; 2xx dışı yanıt teslim
 * sayılmaz (olay outbox'ta yeniden denenir).
 */
class NotificationEventClientTest {

	private static final String URL = "http://notification.test/internal/events";

	private final JsonMapper jsonMapper = JsonMapper.builder().build();
	private MockRestServiceServer server;
	private AuthServiceTokenClient tokens;
	private NotificationEventClient client;

	@BeforeEach
	void setup() {
		RestClient.Builder builder = RestClient.builder();
		server = MockRestServiceServer.bindTo(builder).build();
		tokens = mock(AuthServiceTokenClient.class);
		client = new NotificationEventClient(builder, tokens, "http://notification.test");
	}

	private static Envelope envelope() {
		Map<String, Object> payload = new LinkedHashMap<>();
		payload.put("contentId", "6f1c0a52-8f7e-4c55-9d1e-3b0f1f6f0a01");
		payload.put("actorId", "0f4c5c1e-7a2b-4c3d-8e9f-0a1b2c3d4e5f");
		payload.put("recipientId", "1a2b3c4d-5e6f-4a7b-8c9d-0e1f2a3b4c5d");
		return new Envelope(UUID.fromString("9b8a7c6d-5e4f-4a3b-9c2d-1e0f9a8b7c6d"), "NewsUpvoted", 1,
				Instant.parse("2026-12-19T10:15:30Z"), "content-service",
				UUID.fromString("6f1c0a52-8f7e-4c55-9d1e-3b0f1f6f0a01"), payload);
	}

	@Test
	void deliversTheEnvelopeWithANotificationOnlyIngestToken() {
		when(tokens.token("notification-service", "events:ingest")).thenReturn(Optional.of("svc-token"));
		server.expect(requestTo(URL)).andExpect(method(HttpMethod.POST))
				.andExpect(header("Authorization", "Bearer svc-token"))
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
				.andExpect(request -> {
					JsonNode body = jsonMapper.readTree(((MockClientHttpRequest) request).getBodyAsString());
					assertThat(body.propertyNames()).containsExactlyInAnyOrder("eventId", "eventType", "eventVersion",
							"occurredAt", "producer", "aggregateId", "payload");
					assertThat(body.get("eventId").asString()).isEqualTo("9b8a7c6d-5e4f-4a3b-9c2d-1e0f9a8b7c6d");
					assertThat(body.get("eventType").asString()).isEqualTo("NewsUpvoted");
					assertThat(body.get("eventVersion").asInt()).isEqualTo(1);
					assertThat(Instant.parse(body.get("occurredAt").asString())).isEqualTo("2026-12-19T10:15:30Z");
					assertThat(body.get("producer").asString()).isEqualTo("content-service");
					assertThat(body.get("payload").get("recipientId").asString())
							.isEqualTo("1a2b3c4d-5e6f-4a7b-8c9d-0e1f2a3b4c5d");
				})
				.andRespond(withNoContent());

		client.deliver(envelope());

		server.verify();
	}

	@Test
	void withoutATokenNothingIsSentAndTheEventStaysForRetry() {
		when(tokens.token("notification-service", "events:ingest")).thenReturn(Optional.empty());

		assertThatThrownBy(() -> client.deliver(envelope())).isInstanceOf(IllegalStateException.class);

		server.verify();
	}

	@Test
	void aRefusedOrFailedDeliveryIsNotTreatedAsDelivered() {
		when(tokens.token("notification-service", "events:ingest")).thenReturn(Optional.of("svc-token"));
		for (HttpStatus status : new HttpStatus[] { HttpStatus.UNPROCESSABLE_CONTENT, HttpStatus.FORBIDDEN,
				HttpStatus.SERVICE_UNAVAILABLE }) {
			server.reset();
			server.expect(requestTo(URL)).andRespond(withStatus(status));

			assertThatThrownBy(() -> client.deliver(envelope())).isInstanceOf(RestClientException.class);
			server.verify();
		}
	}

	@Test
	void relayRunsOnlyWhenTheServiceIdentityIsConfigured() {
		when(tokens.configured()).thenReturn(false);
		assertThat(client.isConfigured()).isFalse();
		when(tokens.configured()).thenReturn(true);
		assertThat(client.isConfigured()).isTrue();
	}
}
