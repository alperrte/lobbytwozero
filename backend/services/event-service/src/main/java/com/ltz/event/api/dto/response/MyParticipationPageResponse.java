package com.ltz.event.api.dto.response;

import java.util.List;

/** Oturum sahibinin katılım geçmişini sayfa bilgisi ve filtreye uyan toplamla taşır. */
public record MyParticipationPageResponse(
		List<MyParticipationResponse> items,
		int page,
		int size,
		long totalItems,
		int totalPages,
		boolean hasNext) {
}
