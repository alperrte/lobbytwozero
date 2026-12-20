package com.ltz.event.api.dto.response;

import java.util.List;

/** Görüntüleme izni olan kullanıcıya katılımcı sayfasını ve devam bilgisini taşır. */
public record ParticipantPageResponse(
		List<ParticipantResponse> items,
		int page,
		int size,
		long totalItems,
		int totalPages,
		boolean hasNext) {
}
