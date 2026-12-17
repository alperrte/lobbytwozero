package com.ltz.hardware.api.dto.response;

/**
 * Görsel meta verisi; bayt içeriği ayrı {@code GET /deal-posts/{id}/image} ucundan gelir.
 * {@code version} önbellek anahtarıdır.
 */
public record DealImageInfo(int width, int height, String mimeType, long version) { }
