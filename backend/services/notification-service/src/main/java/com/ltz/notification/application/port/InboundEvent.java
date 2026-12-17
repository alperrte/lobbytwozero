package com.ltz.notification.application.port;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Ortak olay zarfı (docs/architecture.md §6.2); yük, üreticinin sözleşmesine göre çevirici tarafından okunur. */
public record InboundEvent(UUID eventId, String eventType, int eventVersion, Instant occurredAt, String producer,
		UUID aggregateId, Map<String, Object> payload) {
}
