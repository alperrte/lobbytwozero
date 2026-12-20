package com.ltz.content.infrastructure.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.ltz.content.application.port.EventDeliveryPort;

/**
 * Haber ve haber yorumu raporlarını ({@code ContentReported}) admin-service içindeki ucuna ({@code POST /internal/events})
 * iletir. Her çağrı Auth'tan alınan, yalnız admin-service'e bağlı ({@code aud}) ve yalnız {@code events:ingest} kapsamlı servis
 * token'ıyla yapılır; token alınamazsa çağrı yapılmaz ve olay outbox'ta yeniden denenir. Adres
 * {@code ltz.clients.admin-service.url} ile gelir; teslim mantığı {@link ServiceEventSender}'dadır.
 */
@Component
public class AdminEventClient implements EventDeliveryPort {

	static final String AUDIENCE = "admin-service";

	private final ServiceEventSender sender;

	public AdminEventClient(RestClient.Builder builder, AuthServiceTokenClient tokens,
			@Value("${ltz.clients.admin-service.url:http://admin-service:8080}") String adminUrl) {
		this.sender = new ServiceEventSender(builder, tokens, adminUrl, AUDIENCE);
	}

	@Override
	public boolean isConfigured() {
		return sender.isConfigured();
	}

	/** Zarfı admin-service'e iletir; token alınamazsa ya da admin-service hata dönerse istisna fırlatır (outbox yeniden dener). */
	@Override
	public void deliver(Envelope envelope) {
		sender.send(envelope);
	}
}
