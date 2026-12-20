package com.ltz.content.infrastructure.client.dto.response;

import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * game-service toplu kart yanıtı. {@code items} bulunan ve kullanılabilir oyunlardır; {@code unavailable} istenip de olmayan,
 * arşivlenmiş ya da birleştirilmiş kimliklerdir (istemci yalnız {@code items} içine bakar). Yalnız ihtiyaç duyulan alanlar
 * okunur; game-service kart alanları genişleyebilir.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GameBatchResponse(List<Item> items, List<UUID> unavailable) {

	/** Bulunan oyun kartı; yalnız kimlik okunur. */
	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Item(UUID gameId) {
	}
}
