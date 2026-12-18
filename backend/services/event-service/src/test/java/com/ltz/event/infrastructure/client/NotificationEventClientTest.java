package com.ltz.event.infrastructure.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

import com.ltz.event.application.port.NotificationDeliveryPort.Envelope;
import com.ltz.event.application.port.NotificationDeliveryPort.RejectedException;
import com.ltz.event.application.port.NotificationDeliveryPort.UnavailableException;

/** notification-service {@code POST /internal/events} sözleşmesi; sahte HTTP (MockRestServiceServer), gerçek servis değildir. */
class NotificationEventClientTest {

	private static final String URL = "http://notification.test/internal/events";
	private static final String TOKEN = "synthetic.service.token";

	private final AuthServiceTokenClient tokens = mock(AuthServiceTokenClient.class);
	private MockRestServiceServer server;
	private NotificationEventClient client;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder();
		server = MockRestServiceServer.bindTo(builder).build();
		client = new NotificationEventClient(builder, tokens, "http://notification.test");
	}

	@Test
	void postsTheEnvelopeWithATargetBoundIngestToken() {
		when(tokens.token("notification-service", "events:ingest")).thenReturn(Optional.of(TOKEN));
		server.expect(requestTo(URL)).andExpect(method(HttpMethod.POST))
				.andExpect(header("Authorization", "Bearer " + TOKEN))
				.andExpect(content().json("{\"eventType\":\"EventCancelled\",\"eventVersion\":1,"
						+ "\"producer\":\"event-service\",\"payload\":{\"title\":\"Turnuva\"}}"))
				.andRespond(withSuccess("{\"outcome\":\"PROCESSED\"}", org.springframework.http.MediaType.APPLICATION_JSON));
		client.deliver(envelope());
		server.verify();
	}

	@Test
	void missingTokenMakesDeliveryUnavailableWithoutCallingNotification() {
		when(tokens.token("notification-service", "events:ingest")).thenReturn(Optional.empty());
		Envelope envelope = envelope();
		assertThrows(UnavailableException.class, () -> client.deliver(envelope));
		server.verify();
	}

	@Test
	void badRequestIsPermanentAndServerErrorIsTransient() {
		when(tokens.token("notification-service", "events:ingest")).thenReturn(Optional.of(TOKEN));
		server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST));
		Envelope rejected = envelope();
		assertThrows(RejectedException.class, () -> client.deliver(rejected));
		server.reset();
		server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
		Envelope transientFailure = envelope();
		assertThrows(HttpServerErrorException.class, () -> client.deliver(transientFailure));
	}

	@Test
	void configurationFollowsTheAuthClient() {
		when(tokens.configured()).thenReturn(false);
		assertFalse(client.isConfigured());
		when(tokens.configured()).thenReturn(true);
		assertTrue(client.isConfigured());
	}

	private static Envelope envelope() {
		UUID eventId = UUID.randomUUID();
		return new Envelope(UUID.randomUUID(), "EventCancelled", 1, Instant.parse("2026-12-15T10:00:00Z"),
				"event-service", eventId, Map.of("title", "Turnuva"));
	}
}
