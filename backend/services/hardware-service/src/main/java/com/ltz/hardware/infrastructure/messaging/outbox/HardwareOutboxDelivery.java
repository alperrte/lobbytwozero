package com.ltz.hardware.infrastructure.messaging.outbox;

import com.ltz.hardware.domain.enums.HardwareModerationEventType;
import java.time.Instant;
import java.util.UUID;

/** Teslim için sahiplenilmiş outbox satırı; {@code envelope} saklanan olay zarfının JSON metnidir. */
public record HardwareOutboxDelivery(UUID id, HardwareModerationEventType type, int attempts, Instant occurredAt,
        String envelope) { }
