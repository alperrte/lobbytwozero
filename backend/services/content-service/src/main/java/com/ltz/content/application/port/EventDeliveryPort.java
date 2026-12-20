package com.ltz.content.application.port;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Outbox olayının alıcı servise teslimi (notification-service {@code POST /internal/events}). */
public interface EventDeliveryPort {

	/** Servisler arası olay zarfı (docs/architecture.md §6.2); {@code eventId} alıcıda tekilleştirme anahtarıdır. */
	record Envelope(UUID eventId, String eventType, int eventVersion, Instant occurredAt, String producer,
			UUID aggregateId, Map<String, Object> payload) {
	}

	/** Teslim edemezse çalışma zamanı hatası fırlatır; yeniden deneme outbox relay'indedir. */
	void deliver(Envelope envelope);

	/** Servis kimliği (Auth istemci gizli anahtarı) tanımlı değilse relay olay denemez. */
	boolean isConfigured();
}
