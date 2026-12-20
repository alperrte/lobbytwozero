package com.ltz.content.api.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.ltz.content.domain.enums.ContentStatus;
import com.ltz.content.domain.enums.ContentType;

/**
 * Yönetim listesi kartı: kendi içeriklerim ya da (yöneticiye) resmî duyurular, her durumda. {@code publishedAt} taslakta,
 * {@code removedAt}/{@code removalReason} kaldırılmamış içerikte null'dır; karar veren yetkili dönmez. {@code interaction}
 * oy/yorum sayaçlarıdır (V200; profildeki Haberler sekmesi için).
 */
public record ManagedContentCardResponse(
		UUID id,
		UUID authorId,
		ContentType type,
		ContentStatus status,
		String locale,
		String title,
		String summary,
		UUID gameId,
		UUID eventId,
		CampaignResponse campaign,
		List<String> categories,
		String coverImageUrl,
		String coverImageAlt,
		boolean featured,
		Instant createdAt,
		Instant updatedAt,
		Instant publishedAt,
		Instant removedAt,
		String removalReason,
		InteractionResponse interaction) {
}
