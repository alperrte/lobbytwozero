package com.ltz.community.application.port;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * Herkese açık forum listesi sorgusu (yalnız VISIBLE forumlar). Filtreler (null/boş = uygulanmaz): {@code gameId};
 * {@code text} başlıkta arar ve {@code gameIds} oyuna göre eşler, ikisi birlikteyse VEYA ile birleşir;
 * {@code followerId} ile {@code followed} çağıranın takip ettiği (true) ya da etmediği (false) forumları seçer.
 * {@code afterCreatedAt}/{@code afterId} eskiden yeniye keyset konumudur.
 */
public record ForumSearchCriteria(
		UUID gameId,
		Set<UUID> gameIds,
		String text,
		UUID followerId,
		Boolean followed,
		Instant afterCreatedAt,
		UUID afterId) {
}
