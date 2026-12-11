package com.ltz.event.api.dto.response;

import java.util.List;

public record MyParticipationPageResponse(
		List<MyParticipationResponse> items,
		int page,
		int size,
		long totalItems,
		int totalPages,
		boolean hasNext) {
}
