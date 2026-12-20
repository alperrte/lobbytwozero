package com.ltz.content.api.dto.response;

import java.util.List;

/**
 * {@code GET /contents} yanıtı (herkese açık akış). Keyset sayfası: {@code nextCursor} doluysa sonraki sayfa vardır (opak
 * imleç; aynı filtrelerle istenmelidir). Toplam sayı döndürülmez, bu yüzden COUNT sorgusu yoktur.
 */
public record ContentPageResponse(List<ContentCardResponse> items, String nextCursor) {
}
