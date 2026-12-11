package com.ltz.event.api.dto.response;

import java.time.Instant;
import java.util.UUID;

/**
 * Katılımcı (EVT-12, karar 8A): yalnız hesap kimliği ve kayıt zamanı. Ad ve avatar User Service toplu profil ucundan
 * alınır.
 */
public record ParticipantResponse(UUID userId, Instant joinedAt) {
}
