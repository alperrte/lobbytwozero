package com.ltz.content.infrastructure.client.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * event-service etkinlik detayından ({@code GET /api/v1/event/events/{id}}) yalnız ihtiyaç duyulan alanlar: kimlik, durum ve
 * bitiş zamanı; bağlanabilirlik kararı bunlarla verilir. Diğer alanlar genişleyebilir.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record EventStateResponse(UUID id, String status, Instant endsAt) {
}
