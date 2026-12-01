package com.ltz.content.infrastructure.client;

import java.time.Clock;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.ltz.content.application.port.EventCatalogPort;
import com.ltz.content.domain.exception.AuthenticationRequiredException;
import com.ltz.content.domain.exception.EventCatalogUnavailableException;
import com.ltz.content.infrastructure.client.dto.response.EventStateResponse;

/**
 * event-service'in mevcut detay ucuyla ({@code GET /api/v1/event/events/{id}}, oturum ister) bir etkinliğin
 * bağlanabilirliğini doğrular. Çağrı yalnız kullanıcı isteği sırasında yapılır ve <b>o kullanıcının kendi access
 * token'ı</b> iletilir (docs/service-docs/docs-auth/servis-sozlesmeleri.md §3.5, kullanıcı adına çağrı): token
 * saklanmaz, loglanmaz, yalnız yapılandırılan event-service adresine gider ve yönlendirme izlenmez. Zaman aşımı
 * {@code spring.http.clients.*} ile gelir; yeniden deneme yoktur. Doğrulanamayan her durum (401/403 dahil) "servis
 * kullanılamıyor" sayılır: bağlantı doğrulanmadan yazılmaz.
 */
@Component
public class EventServiceClient implements EventCatalogPort {

	/** Bağlanabilir durumlar; event-service bugün süresi geçen etkinliğin durumunu değiştirmediği için bitiş de denetlenir. */
	private static final Set<String> OPEN_STATUSES = Set.of("PLANNED", "ACTIVE");
	private static final Set<String> KNOWN_STATUSES = Set.of("PLANNED", "ACTIVE", "COMPLETED", "CANCELLED");

	private final RestClient restClient;
	private final Clock clock;

	public EventServiceClient(RestClient.Builder builder, @Value("${ltz.clients.event-service.url}") String baseUrl,
			Clock clock) {
		this.restClient = builder.baseUrl(baseUrl).build();
		this.clock = clock;
	}

	@Override
	public boolean isLinkable(UUID eventId) {
		String bearer = "Bearer " + currentAccessToken();
		EventStateResponse event;
		try {
			event = restClient.get()
					.uri("/api/v1/event/events/{eventId}", eventId)
					.header(HttpHeaders.AUTHORIZATION, bearer)
					.retrieve()
					.body(EventStateResponse.class);
		} catch (HttpClientErrorException.NotFound _) {
			return false;
		} catch (RestClientException exception) {
			throw new EventCatalogUnavailableException(exception);
		}
		if (event == null || !eventId.equals(event.id()) || event.endsAt() == null || event.status() == null
				|| !KNOWN_STATUSES.contains(event.status())) {
			throw new EventCatalogUnavailableException(new IllegalStateException("Unexpected event response"));
		}
		return OPEN_STATUSES.contains(event.status()) && event.endsAt().isAfter(Instant.now(clock));
	}

	private static String currentAccessToken() {
		if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken authentication) {
			return authentication.getToken().getTokenValue();
		}
		throw new AuthenticationRequiredException("Authentication is required.");
	}
}
