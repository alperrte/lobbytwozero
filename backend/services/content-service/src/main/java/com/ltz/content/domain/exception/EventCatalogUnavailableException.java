package com.ltz.content.domain.exception;

/** event-service doğrulanamadı (zaman aşımı, bağlantı veya beklenmeyen yanıt); bağlantı doğrulanmadan yazılmaz. */
public class EventCatalogUnavailableException extends RuntimeException {

	public EventCatalogUnavailableException(Throwable cause) {
		super("The event service is temporarily unavailable.", cause);
	}
}
