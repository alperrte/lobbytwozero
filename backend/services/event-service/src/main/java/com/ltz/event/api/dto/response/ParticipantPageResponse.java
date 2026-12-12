package com.ltz.event.api.dto.response;

import java.util.List;

public record ParticipantPageResponse(
		List<ParticipantResponse> items,
		int page,
		int size,
		long totalItems,
		int totalPages,
		boolean hasNext) {
}
