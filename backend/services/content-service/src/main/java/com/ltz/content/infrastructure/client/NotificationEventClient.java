package com.ltz.content.infrastructure.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.ltz.content.application.port.EventDeliveryPort;

/**
 * Haber etkileşim olaylarını notification-service iç ucuna ({@code POST /internal/events}) iletir. Her çağrı Auth'tan alınan,
 * yalnız notification-service'e bağlı ({@code aud}) ve yalnız {@code events:ingest} kapsamlı servis token'ıyla yapılır; token
 * alınamazsa çağrı yapılmaz ve olay outbox'ta yeniden denenir. Zaman aşımı ayarları {@code spring.http.clients.*} ile gelir.
 */
@Component
public class NotificationEventClient implements EventDeliveryPort {

	static final String EVENTS_PATH = "/internal/events";
	static final String AUDIENCE = "notification-service";
	static final String SCOPE = "events:ingest";

	private final RestClient client;
	private final AuthServiceTokenClient tokens;

	public NotificationEventClient(RestClient.Builder builder, AuthServiceTokenClient tokens,
			@Value("${ltz.clients.notification-service.url:http://notification-service:8080}") String notificationUrl) {
		this.client = builder.clone().baseUrl(notificationUrl).build();
		this.tokens = tokens;
	}

	@Override
	public boolean isConfigured() {
		return tokens.configured();
	}

	@Override
	public void deliver(Envelope envelope) {
		String token = tokens.token(AUDIENCE, SCOPE)
				.orElseThrow(() -> new IllegalStateException("No service token for notification-service"));
		client.post()
				.uri(EVENTS_PATH)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.body(envelope)
				.retrieve()
				.toBodilessEntity();
	}
}
