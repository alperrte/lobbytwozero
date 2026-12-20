package com.ltz.content.domain.exception;

/**
 * game-service doğrulanamadı (zaman aşımı, bağlantı veya beklenmeyen yanıt); oyun ilişkisi doğrulanmadan yazılmaz. Neden
 * {@code cause} olarak zorunlu taşınır, yalnız sınıf adı loglanır; {@code GlobalExceptionHandler} 503 döner.
 */
public class GameCatalogUnavailableException extends RuntimeException {

	public GameCatalogUnavailableException(Throwable cause) {
		super("The game catalog is temporarily unavailable.", cause);
	}
}
