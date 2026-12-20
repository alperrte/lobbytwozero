package com.ltz.community.api.dto.request;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.ltz.community.domain.enums.PostCategory;
import com.ltz.community.domain.enums.FeedScope;
import com.ltz.community.domain.enums.PostSort;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Gönderi akışı sorgu parametreleri. {@code limit} varsayılanı 20, üst sınırı 50'dir; {@code q} gönderi
 * içeriğinde arar (en az 2, en çok 100 karakter, kontrol karakteri içermez). Filtreler (COM-12): {@code gameId}
 * (ilişkili oyun), {@code forumId} (forum konuları), {@code category}, {@code from} (dahil) ve {@code to} (hariç) oluşturulma zamanı (ISO-8601).
 * Sıralama (COM-13): {@code sort} öncelik sırasıyla en çok 4 ölçüt alır (tekrarlanan parametre ya da virgülle):
 * NEWEST (varsayılan), OLDEST, POPULAR, MOST_LIKED (yukarı oy), MOST_REPOSTED (görünür repost). NEWEST ile OLDEST
 * birlikte ve aynı ölçütün tekrarı 400'dür; zaman yönü verilmezse eşitlikte en yeni önce gelir. Kapsam: {@code scope} = ALL (varsayılan)
 * veya FOLLOWING (yalnız takip edilen forumların konuları; oturum gerekir, misafire 401).
 */
public record PostFeedRequest(
		@Size(max = 100) @Pattern(regexp = "[^\\x00-\\x1F\\x7F]*", message = "must not contain control characters") String q,
		UUID gameId,
		UUID forumId,
		PostCategory category,
		Instant from,
		Instant to,
		@Size(max = 4) List<PostSort> sort,
		@Min(1) @Max(50) Integer limit,
		@Size(max = 200) String cursor,
		FeedScope scope) {
}
