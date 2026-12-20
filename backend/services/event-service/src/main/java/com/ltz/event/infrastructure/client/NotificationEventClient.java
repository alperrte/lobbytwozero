package com.ltz.event.infrastructure.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import com.ltz.event.application.port.NotificationDeliveryPort;

/**
 * Olayları notification-service'in iç ucuna ({@code POST /internal/events}) RestClient ile iletir. Her çağrı Auth'tan
 * alınan, hedefe bağlı ({@code aud=notification-service}) ve {@code scope=events:ingest} taşıyan servis token'ıyla
 * yapılır ({@link AuthServiceTokenClient}); başka kimlik mekanizması yoktur. Zaman aşımı/yönlendirme ayarları
 * {@code spring.http.clients.*} ile gelir (3 sn bağlantı, 5 sn okuma); yeniden deneme outbox relay'indedir.
 */
@Component
public class NotificationEventClient implements NotificationDeliveryPort {

	static final String EVENTS_PATH = "/internal/events";
	static final String AUDIENCE = "notification-service";
	static final String SCOPE = "events:ingest";

	private final RestClient client;
	private final AuthServiceTokenClient tokens;

	public NotificationEventClient(RestClient.Builder builder, AuthServiceTokenClient tokens,
			@Value("${ltz.clients.notification-service.url}") String notificationUrl) {
		this.client = builder.clone().baseUrl(notificationUrl).build();
		this.tokens = tokens;
	}

	/** Teslimat için servis token'ı alınabilecek yapılandırmanın varlığını denetler. */
	@Override
	public boolean isConfigured() {
		return tokens.configured();
	}

	/** Bildirim zarfını servis token'ıyla gönderir. Geçersiz isteği kalıcı ret olarak bildirir. */
	@Override
	public void deliver(Envelope envelope) {
		String token = tokens.token(AUDIENCE, SCOPE)
				.orElseThrow(() -> new UnavailableException("No service token for notification-service"));
		try {
			client.post()
					.uri(EVENTS_PATH)
					.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
					.contentType(MediaType.APPLICATION_JSON)
					.body(envelope)
					.retrieve()
					.toBodilessEntity();
		} catch (HttpClientErrorException.BadRequest exception) {
			throw new RejectedException("notification-service rejected the event", exception);
		}
	}
}
