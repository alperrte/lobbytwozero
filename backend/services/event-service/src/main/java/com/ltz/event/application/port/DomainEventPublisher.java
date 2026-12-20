package com.ltz.event.application.port;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Servisler arası olay yayını (docs/architecture.md §6.2). Olay, çağıranın açık transaction'ına yazılır: iş verisi geri
 * alınırsa olay da geri alınır, iş verisi kaydedilirse olay kaybolmaz. Teslim, transaction dışında relay tarafından
 * yapılır.
 */
public interface DomainEventPublisher {

	/** Alan olayını iş verisiyle birlikte kaydedilmek üzere yayıncıya iletir. */
	void publish(String aggregateType, UUID aggregateId, String eventType, Map<String, Object> payload,
			Instant occurredAt);
}
