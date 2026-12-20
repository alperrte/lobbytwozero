package com.ltz.content.infrastructure.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.ltz.content.application.port.GameIdentityDecisionPort;
import com.ltz.content.application.service.GameIdentityParticipantService;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Content → Game kesin karar sorgusu ({@code GET /internal/v1/game-identity/operations/{id}/decision}); hedef
 * {@code game-service}, kapsam {@code game-identity:decision:read}, token Auth'tan {@link AuthServiceTokenClient} ile alınır.
 * Retry yok. PENDING, 404, 4xx/5xx, bağlantı ve bozuk yanıt boş döner; çağıran engeli tutar (fail-closed). Kullanıcı:
 * {@code GameIdentityDecisionResolver} (Game'in bildirimi gelmeyen açık operasyonlar için periyodik kurtarma).
 */
@Component
public class GameIdentityDecisionClient implements GameIdentityDecisionPort {
	/** Token'ın bağlanacağı hedef ({@code aud}). */
	public static final String GAME_AUDIENCE = "game-service";
	/** Karar sorgusu için istenen servis token kapsamı. */
	public static final String DECISION_SCOPE = "game-identity:decision:read";
	private static final Logger LOG = LoggerFactory.getLogger(GameIdentityDecisionClient.class);

	private final RestClient client;
	private final AuthServiceTokenClient tokens;

	/**
	 * Game adresi {@code ltz.clients.game-service.url} ile gelir; zaman aşımı ve yönlendirme ayarı
	 * {@code spring.http.clients.*}'tur.
	 */
	public GameIdentityDecisionClient(RestClient.Builder builder, AuthServiceTokenClient tokens,
			@Value("${ltz.clients.game-service.url}") String baseUrl) {
		this.client = builder.clone().baseUrl(baseUrl).build();
		this.tokens = tokens;
	}

	/** Game'in yanıtı; bilinmeyen alanlar yok sayılır. */
	@JsonIgnoreProperties(ignoreUnknown = true)
	record DecisionResponse(Integer contractVersion, UUID operationId, String kind, UUID sourceGameId, UUID targetGameId,
			List<String> participants, String state, Integer decisionVersion) { }

	/**
	 * Game'den operasyonun kesin kararını ister. Karar yoksa ya da alınamıyorsa boş döner: token alınamadı, Game henüz karar
	 * vermedi (404/PENDING), HTTP ya da bağlantı hatası, yanıt doğrulamadan geçemedi. Hata istisna olarak yayılmaz; çağıran
	 * boş sonucu "karar yok, engeli koru" diye okur.
	 */
	@Override
	public Optional<GameDecision> decision(UUID operationId) {
		Optional<String> token = tokens.token(GAME_AUDIENCE, DECISION_SCOPE);
		if (token.isEmpty()) return Optional.empty();
		try {
			var result = client.get().uri("/internal/v1/game-identity/operations/{id}/decision", operationId)
					.headers(headers -> headers.setBearerAuth(token.get())).retrieve().toEntity(DecisionResponse.class);
			return result.getStatusCode().value() == 200 ? valid(operationId, result.getBody()) : Optional.empty();
		} catch (RestClientException _) {
			LOG.warn("Game kimlik kararı sorgulanamadı; engel korunuyor.");
			return Optional.empty();
		}
	}

	/**
	 * Yanıtı doğrular: istenen operasyona ait, desteklenen sözleşme sürümünde, kesin durumlu (COMMITTED/ABORTED; PENDING
	 * kabul edilmez) ve tüm alanları dolu olmalı. Biri eksikse boş döner; yarım karar engeli kaldırmak için kullanılmaz.
	 */
	private static Optional<GameDecision> valid(UUID operationId, DecisionResponse body) {
		if (body == null || !operationId.equals(body.operationId()) || body.contractVersion() == null
				|| body.contractVersion() != GameIdentityParticipantService.CONTRACT_VERSION
				|| body.state() == null || !Set.of("COMMITTED", "ABORTED").contains(body.state())
				|| body.decisionVersion() == null || body.decisionVersion() < 1 || body.kind() == null
				|| body.sourceGameId() == null || body.targetGameId() == null || body.participants() == null)
			return Optional.empty();
		return Optional.of(new GameDecision(body.operationId(), body.kind(), body.sourceGameId(), body.targetGameId(),
				List.copyOf(body.participants()), body.state(), body.decisionVersion()));
	}
}
