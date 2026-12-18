package com.ltz.event.application.port;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Olay zarfını notification-service'in iç ucuna ({@code POST /internal/events}) iletir. */
public interface NotificationDeliveryPort {

	/** Teslim için servis token'ı alınabilir mi (Auth adresi ve istemci gizli anahtarı tanımlı mı). */
	boolean isConfigured();

	/**
	 * Zarfı teslim eder. Token alınamazsa {@link UnavailableException} (olay denemesi tüketilmez), alıcı olayı kalıcı
	 * olarak reddederse {@link RejectedException}; diğer hatalar geçicidir ve yeniden denenir.
	 */
	void deliver(Envelope envelope);

	/** Ortak olay zarfı (docs/architecture.md §6.2). */
	record Envelope(UUID eventId, String eventType, int eventVersion, Instant occurredAt, String producer,
			UUID aggregateId, Map<String, Object> payload) {
	}

	/** Servis token'ı alınamadı (Auth erişilemez ya da bu servis çiftine izin yok); olay bekletilir. */
	final class UnavailableException extends RuntimeException {

		private static final long serialVersionUID = 1L;

		public UnavailableException(String message) {
			super(message);
		}
	}

	/** Alıcı olayı sözleşmeye aykırı buldu (400); aynı olayı yeniden göndermek sonucu değiştirmez. */
	final class RejectedException extends RuntimeException {

		private static final long serialVersionUID = 1L;

		public RejectedException(String message, Throwable cause) {
			super(message, cause);
		}
	}
}
