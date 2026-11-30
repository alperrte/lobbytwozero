package com.ltz.content.infrastructure.client.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** event-service etkinlik detayından yalnız ihtiyaç duyulan alanlar; diğer alanlar genişleyebilir. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record EventStateResponse(UUID id, String status, Instant endsAt) {
}
