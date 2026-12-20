package com.ltz.content.infrastructure.client;

import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.ltz.content.application.port.GameCatalogPort;
import com.ltz.content.domain.exception.GameCatalogUnavailableException;
import com.ltz.content.infrastructure.client.dto.request.GameBatchRequest;
import com.ltz.content.infrastructure.client.dto.response.GameBatchResponse;

/**
 * game-service toplu kart ucuyla ({@code POST /api/v1/game/games/batch}, anonim; token gerekmez) tek bir oyun kimliğinin
 * katalogda var ve kullanılabilir olduğunu doğrular; bir içeriğe oyun bağlanırken kullanılır. Zaman aşımı ve yönlendirme
 * ayarları {@code spring.http.clients.*} ile gelir; hata halinde yeniden deneme yapılmaz.
 */
@Component
public class GameServiceClient implements GameCatalogPort {

	private final RestClient restClient;
	private final String batchPath;

	/** Adres {@code ltz.clients.game-service.url}, uç yolu {@code ltz.clients.game-service.batch-path} ile gelir. */
	public GameServiceClient(RestClient.Builder builder, @Value("${ltz.clients.game-service.url}") String baseUrl,
			@Value("${ltz.clients.game-service.batch-path:/api/v1/game/games/batch}") String batchPath) {
		this.restClient = builder.baseUrl(baseUrl).build();
		this.batchPath = batchPath;
	}

	/**
	 * Oyun kimliği katalogda kullanılabilir mi. Yanıttaki {@code items} listesinde kimlik varsa true; yoksa (bilinmeyen ya da
	 * kullanılamaz oyun) false. Bağlantı/HTTP hatası ya da boş yanıt {@link GameCatalogUnavailableException} fırlatır: Game'e
	 * ulaşılamadığında oyun bağlantısı kaydedilmez.
	 */
	@Override
	public boolean isAvailable(UUID gameId) {
		GameBatchResponse response;
		try {
			response = restClient.post()
					.uri(batchPath)
					.contentType(MediaType.APPLICATION_JSON)
					.body(new GameBatchRequest(List.of(gameId)))
					.retrieve()
					.body(GameBatchResponse.class);
		} catch (RestClientException exception) {
			throw new GameCatalogUnavailableException(exception);
		}
		// Gövdesiz/bozuk yanıt "oyun yok" ile karıştırılmaz; katalog doğrulanamadı sayılır.
		if (response == null || response.items() == null) {
			throw new GameCatalogUnavailableException(new IllegalStateException("Empty game catalog response"));
		}
		return response.items().stream().anyMatch(item -> gameId.equals(item.gameId()));
	}
}
