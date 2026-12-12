package com.ltz.event.api.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.ltz.event.domain.enums.ParticipationStatus;

/**
 * Kullanıcının kendi kayıt geçmişi öğesi (EVT-23). {@code status} <b>kayıt</b> durumudur: tamamlanmış bir etkinlikte
 * {@code ACTIVE}, kaydın bitişe kadar korunduğunu gösterir; kullanıcının fiilen katıldığı doğrulanmamıştır (karar 5B,
 * yoklama yoktur).
 */
public record MyParticipationResponse(
		UUID participationId,
		ParticipationStatus status,
		Instant joinedAt,
		Instant cancelledAt,
		EventSummaryResponse event) {
}
