package com.ltz.content.infrastructure.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.ltz.content.application.port.EventDeliveryPort;

/**
 * Haber etkileşim olaylarını ({@code NewsUpvoted}, {@code NewsCommented}) notification-service içindeki ucuna
 * ({@code POST /internal/events}) iletir. Her çağrı Auth'tan alınan, yalnız notification-service'e bağlı ({@code aud}) ve yalnız
 * {@code events:ingest} kapsamlı servis token'ıyla yapılır; token alınamazsa çağrı yapılmaz ve olay outbox'ta yeniden
 * denenir. Zaman aşımı ayarları {@code spring.http.clients.*} ile gelir; teslim mantığı {@link ServiceEventSender}'dadır.
 */
@Component
public class NotificationEventClient implements EventDeliveryPort {

	static final String AUDIENCE = "notification-service";

	private final ServiceEventSender sender;

	public NotificationEventClient(RestClient.Builder builder, AuthServiceTokenClient tokens,
			@Value("${ltz.clients.notification-service.url:http://notification-service:8080}") String notificationUrl) {
		this.sender = new ServiceEventSender(builder, tokens, notificationUrl, AUDIENCE);
	}

	@Override
	public boolean isConfigured() {
		return sender.isConfigured();
	}

	/** Zarfı notification-service'e iletir; token alınamazsa ya da alıcı hata dönerse istisna fırlatır (outbox yeniden dener). */
	@Override
	public void deliver(Envelope envelope) {
		sender.send(envelope);
	}
}
