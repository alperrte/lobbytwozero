package com.ltz.content.infrastructure.client;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import com.ltz.content.application.port.EventDeliveryPort.Envelope;
import com.ltz.content.infrastructure.security.TokenClaims;

/**
 * {@link AdminEventClient} ve {@link NotificationEventClient} için ortak teslim mantığı: olay zarfını bir hedef servisin
 * {@code POST /internal/events} ucuna, Auth'tan alınan servis token'ıyla iletir. İki alıcının tek farkı adres ve token
 * hedefidir ({@code aud}); bu yüzden gövde tek yerde tutulur. Kapsam her zaman {@link TokenClaims#EVENT_INGEST_SCOPE}'tur.
 */
final class ServiceEventSender {

	/** Alıcı servislerin ortak olay giriş ucu. */
	private static final String EVENTS_PATH = "/internal/events";

	private final RestClient client;
	private final AuthServiceTokenClient tokens;
	private final String audience;

	/**
	 * @param baseUrl alıcı servisin adresi
	 * @param audience token'ın bağlanacağı hedef servis adı ({@code aud}); aynı zamanda hata iletisinde geçer
	 */
	ServiceEventSender(RestClient.Builder builder, AuthServiceTokenClient tokens, String baseUrl, String audience) {
		// Ortak builder başka istemcileri etkilemesin diye klonlanır.
		this.client = builder.clone().baseUrl(baseUrl).build();
		this.tokens = tokens;
		this.audience = audience;
	}

	/** Auth istemci gizli anahtarı tanımlı mı; değilse token alınamaz ve relay olay denemez. */
	boolean isConfigured() {
		return tokens.configured();
	}

	/**
	 * Zarfı alıcıya iletir. Token alınamazsa hiç istek atılmaz ve {@link IllegalStateException} fırlatılır; alıcı 4xx/5xx
	 * dönerse ya da bağlantı kurulamazsa {@code RestClient} kendi istisnasını fırlatır. İkisinde de outbox olayı yeniden dener.
	 */
	void send(Envelope envelope) {
		String token = tokens.token(audience, TokenClaims.EVENT_INGEST_SCOPE)
				.orElseThrow(() -> new IllegalStateException("No service token for " + audience));
		client.post()
				.uri(EVENTS_PATH)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.body(envelope)
				.retrieve()
				.toBodilessEntity();
	}
}
