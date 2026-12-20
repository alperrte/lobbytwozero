package com.ltz.community.api.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.ltz.community.domain.enums.PostCategory;

/**
 * Repost'un kaynağı (orijinal gönderi). {@code available = true} iken orijinalin sahibi, içeriği ve görselleri açık
 * atıf olarak gelir. Orijinal silinmiş, gizlenmiş ya da (gizli forum nedeniyle) erişilemezse yalnız {@code postId}
 * ve {@code available = false} döner; içerik ve sahip bilgisi sızdırılmaz. {@code spoiler = true} (easter egg türlü içerik)
 * ise gövde ve görseller repost üzerinden gösterilmez; yalnız kaynağın var olduğu bildirilir.
 */
public record RepostSourceResponse(
		UUID postId,
		boolean available,
		UUID authorId,
		UUID gameId,
		PostCategory category,
		String body,
		Instant createdAt,
		List<PostImageResponse> images,
		boolean spoiler) {

	/** {@code spoiler} alanı olmadan kurar; spoiler olmayan (varsayılan) kaynak anlamına gelir. */
	public RepostSourceResponse(UUID postId, boolean available, UUID authorId, UUID gameId, PostCategory category,
			String body, Instant createdAt, List<PostImageResponse> images) {
		this(postId, available, authorId, gameId, category, body, createdAt, images, false);
	}

	/** Erişilemeyen kaynak için içeriksiz iskelet: yalnız orijinalin kimliği ve {@code available = false}. */
	public static RepostSourceResponse unavailable(UUID postId) {
		return new RepostSourceResponse(postId, false, null, null, null, null, null, List.of());
	}
}
