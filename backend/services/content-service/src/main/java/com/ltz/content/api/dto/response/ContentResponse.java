package com.ltz.content.api.dto.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.ltz.content.domain.enums.ContentStatus;
import com.ltz.content.domain.enums.ContentType;

/**
 * İçerik görünümü. Metin ({@code title}, {@code summary}, {@code body}) {@code locale} alanındaki dildedir: istenen dilde
 * çeviri varsa o, yoksa içeriğin ilk dilindeki çeviri sunulur; {@code availableLocales} mevcut çevirileri listeler.
 * {@code publishedAt} taslakta null'dır. {@code removedAt}/{@code removalReason} yalnız moderatörce kaldırılmış (REMOVED)
 * içerikte dolu olur; kaldırılmış içeriği yalnız yazarı (resmî duyuruda ayrıca her yönetici) görür; karar veren yetkili
 * dönmez. {@code eventId} bağlı etkinliktir; {@code campaign} yalnız kampanya içeriğinde doludur. {@code interaction} oy/yorum
 * sayaçları ve çağıranın oyudur (V200).
 */
public record ContentResponse(
		UUID id,
		UUID authorId,
		ContentType type,
		ContentStatus status,
		String locale,
		String title,
		String summary,
		String body,
		List<ContentImageResponse> images,
		Instant createdAt,
		Instant updatedAt,
		UUID gameId,
		List<String> categories,
		List<ContentSourceResponse> sources,
		boolean featured,
		Instant publishedAt,
		List<String> availableLocales,
		Instant removedAt,
		String removalReason,
		UUID eventId,
		CampaignResponse campaign,
		InteractionResponse interaction,
		LocalDate sourcePublicationDate) {

	/**
	 * Kaynak yayın tarihi olmayan kısa kurucu. Üretim kodu ({@code ContentMapper}) tam kurucuyu kullanır; bu biçim yalnız
	 * testlerde yanıt kurmayı kolaylaştırır.
	 */
	public ContentResponse(UUID id, UUID authorId, ContentType type, ContentStatus status, String locale, String title,
			String summary, String body, List<ContentImageResponse> images, Instant createdAt, Instant updatedAt, UUID gameId,
			List<String> categories, List<ContentSourceResponse> sources, boolean featured, Instant publishedAt,
			List<String> availableLocales, Instant removedAt, String removalReason, UUID eventId, CampaignResponse campaign,
			InteractionResponse interaction) {
		this(id, authorId, type, status, locale, title, summary, body, images, createdAt, updatedAt, gameId, categories, sources,
				featured, publishedAt, availableLocales, removedAt, removalReason, eventId, campaign, interaction, null);
	}

	/**
	 * Etkileşim özeti ve kaynak yayın tarihi olmayan kısa kurucu (sayaçlar sıfır, tarih null); yalnız testlerde kullanılır,
	 * üretim kodu tam kurucuyu çağırır.
	 */
	public ContentResponse(UUID id, UUID authorId, ContentType type, ContentStatus status, String locale, String title,
			String summary, String body, List<ContentImageResponse> images, Instant createdAt, Instant updatedAt, UUID gameId,
			List<String> categories, List<ContentSourceResponse> sources, boolean featured, Instant publishedAt,
			List<String> availableLocales, Instant removedAt, String removalReason, UUID eventId, CampaignResponse campaign) {
		this(id, authorId, type, status, locale, title, summary, body, images, createdAt, updatedAt, gameId, categories, sources,
				featured, publishedAt, availableLocales, removedAt, removalReason, eventId, campaign, InteractionResponse.NONE, null);
	}
}
