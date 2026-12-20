package com.ltz.content.api.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.ltz.content.domain.enums.ContentType;

/**
 * Akış kartı: gövde taşımaz; {@code coverImageUrl} ilk görselin adresidir (görsel yoksa null). {@code interaction} oy/yorum
 * sayaçları ve çağıranın oyudur (V200).
 */
public record ContentCardResponse(
		UUID id,
		UUID authorId,
		ContentType type,
		String locale,
		String title,
		String summary,
		UUID gameId,
		List<String> categories,
		String coverImageUrl,
		boolean featured,
		Instant publishedAt,
		UUID eventId,
		CampaignResponse campaign,
		String coverImageAlt,
		InteractionResponse interaction) {

	/**
	 * Etkileşim özeti olmayan kısa kurucu (sayaçlar sıfır). Üretim kodu ({@code ContentMapper}) tam kurucuyu kullanır; bu biçim
	 * yalnız testlerde kart kurmayı kolaylaştırır.
	 */
	public ContentCardResponse(UUID id, UUID authorId, ContentType type, String locale, String title, String summary,
			UUID gameId, List<String> categories, String coverImageUrl, boolean featured, Instant publishedAt, UUID eventId,
			CampaignResponse campaign, String coverImageAlt) {
		this(id, authorId, type, locale, title, summary, gameId, categories, coverImageUrl, featured, publishedAt, eventId,
				campaign, coverImageAlt, InteractionResponse.NONE);
	}
}
