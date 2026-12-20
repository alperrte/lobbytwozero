package com.ltz.content.domain.exception;

/**
 * event-service doğrulanamadı (zaman aşımı, bağlantı veya beklenmeyen yanıt); bağlantı doğrulanmadan yazılmaz. Neden
 * {@code cause} olarak zorunlu taşınır, yalnız sınıf adı loglanır; {@code GlobalExceptionHandler} 503 döner.
 */
public class EventCatalogUnavailableException extends RuntimeException {

	public EventCatalogUnavailableException(Throwable cause) {
		super("The event service is temporarily unavailable.", cause);
	}
}
