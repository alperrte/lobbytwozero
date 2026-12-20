package com.ltz.notification.api.dto.response;

import java.util.UUID;

import com.ltz.notification.domain.enums.IngestOutcome;

/** Sonuç bekleyen üreticiye ({@code hardware-service}) dönen olay onayı. */
public record EventAckResponse(UUID eventId, IngestOutcome outcome) {
}
