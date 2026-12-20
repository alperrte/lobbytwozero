package com.ltz.content.api.dto.response;

import java.time.Instant;
import java.util.UUID;

/**
 * Görselin üst verisi (baytlar yok): {@code contentUrl} baytların sunulduğu gateway adresidir. {@code sortOrder} gösterim
 * sırasıdır (en küçüğü kapak). {@code POST /contents/{id}/images} yanıtı ve {@link ContentResponse#images()} öğesidir.
 */
public record ContentImageResponse(
		UUID id,
		UUID contentId,
		String mimeType,
		int sizeBytes,
		int width,
		int height,
		int sortOrder,
		String contentUrl,
		Instant createdAt,
		String altTr,
		String altEn) {
}
