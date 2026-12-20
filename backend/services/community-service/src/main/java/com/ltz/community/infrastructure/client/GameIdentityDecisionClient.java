package com.ltz.community.infrastructure.client;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.ltz.community.application.port.GameIdentityDecisionPort;
import com.ltz.community.application.port.ServiceTokenPort;
import com.ltz.community.domain.exception.ServiceTokenUnavailableException;

/**
 * Community → Game kesin karar sorgusu ({@code GET /internal/v1/game-identity/operations/{id}/decision}); hedef
 * {@code game-service}, Auth'un bu istemciye tanımladığı {@code game-identity:decision:read} kapsamı. Auth istemci secret'ı
 * tanımsızsa hiçbir istek atılmaz (karar yok). Retry yok. PENDING, 404, hata ve bozuk yanıt boş döner; çağıran engeli tutar.
 */
@Component
public class GameIdentityDecisionClient implements GameIdentityDecisionPort {

	public static final String GAME_AUDIENCE = "game-service";
	private static final Logger LOG = LoggerFactory.getLogger(GameIdentityDecisionClient.class);

	private final RestClient client;
	private final ServiceTokenPort tokens;

	public GameIdentityDecisionClient(RestClient.Builder builder, ServiceTokenPort tokens,
			@Value("${ltz.clients.game-service.url}") String baseUrl) {
		this.client = builder.clone().baseUrl(baseUrl).build();
		this.tokens = tokens;
	}

	/** Game'in yanıtı; bilinmeyen alanlar yok sayılır. */
	@JsonIgnoreProperties(ignoreUnknown = true)
	record DecisionResponse(Integer contractVersion, UUID operationId, String kind, UUID sourceGameId, UUID targetGameId,
			List<String> participants, String state, Integer decisionVersion) {
	}

	/** Game'den kesin kararı okur; yalnız 200 yanıt ve doğrulanabilen gövde karar sayılır, diğer her durum boş döner. */
	@Override
	public Optional<GameDecision> decision(UUID operationId) {
		if (!tokens.isConfigured()) {
			return Optional.empty();
		}
		try {
			String token = tokens.tokenFor(GAME_AUDIENCE);
			var result = client.get().uri("/internal/v1/game-identity/operations/{id}/decision", operationId)
					.headers(headers -> headers.setBearerAuth(token)).retrieve().toEntity(DecisionResponse.class);
			return result.getStatusCode().value() == HttpStatus.OK.value() ? valid(operationId, result.getBody()) : Optional.empty();
		} catch (RestClientException | ServiceTokenUnavailableException _) {
			LOG.warn("Game kimlik kararı sorgulanamadı; engel korunuyor.");
			return Optional.empty();
		}
	}

	/**
	 * Yanıt gövdesini doğrular: operasyon kimliği eşleşmeli, sözleşme sürümü 1, durum COMMITTED/ABORTED, karar sürümü en az
	 * 1 olmalı ve zorunlu alanlar dolu olmalıdır. Biri bile tutmazsa karar yok sayılır.
	 */
	private static Optional<GameDecision> valid(UUID operationId, DecisionResponse body) {
		if (body == null || !operationId.equals(body.operationId()) || body.contractVersion() == null || body.contractVersion() != 1
				|| body.state() == null || !Set.of("COMMITTED", "ABORTED").contains(body.state())
				|| body.decisionVersion() == null || body.decisionVersion() < 1 || body.kind() == null
				|| body.sourceGameId() == null || body.targetGameId() == null || body.participants() == null) {
			return Optional.empty();
		}
		return Optional.of(new GameDecision(body.operationId(), body.kind(), body.sourceGameId(), body.targetGameId(),
				List.copyOf(body.participants()), body.state(), body.decisionVersion()));
	}
}
