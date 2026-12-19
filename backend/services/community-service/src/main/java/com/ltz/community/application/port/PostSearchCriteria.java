package com.ltz.community.application.port;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import com.ltz.community.domain.enums.PostCategory;
import com.ltz.community.domain.enums.PostStatus;

/**
 * Gönderi akışı sorgusunun kalıcılık katmanından bağımsız tanımı. Sayfalama keyset tabanlıdır: {@code after}
 * verilirse sıralamaya göre yalnız o konumdan sonraki kayıtlar döner. {@code excludedAuthorIds}, çağıranla engelleme
 * ilişkisi olan yazarlardır (COM-21); gönderileri sonuçtan çıkarılır (boş küme = uygulanmaz). {@code text} verilirse gönderi içeriğinde
 * (büyük/küçük harf duyarsız) aranır; LIKE özel karakterleri kalıcılık katmanında kaçırılır. Filtreler
 * (null = uygulanmaz): {@code gameId}, {@code forumId}, {@code followerId} (yalnız bu kullanıcının takip ettiği forumların
 * konuları; forum dışı gönderiler çıkar), {@code category}, {@code createdFrom} (dahil), {@code createdTo} (hariç).
 */
public record PostSearchCriteria(
		Set<PostStatus> statuses,
		UUID authorId,
		Set<UUID> excludedAuthorIds,
		String text,
		UUID gameId,
		UUID forumId,
		UUID followerId,
		PostCategory category,
		Instant createdFrom,
		Instant createdTo,
		FeedOrder sort,
		FeedPosition after,
		int limit) {

	/**
	 * Bir sayfanın son kaydının konumu: sıralamada kullanılabilecek bütün anahtar değerleri. {@code score} popülerlik
	 * skoru, {@code likes} yukarı oy, {@code reposts} görünür repost sayısıdır; yalnız sıralamada bulunanlar anlamlıdır.
	 */
	public record FeedPosition(Instant createdAt, UUID id, int score, int likes, int reposts) {
	}
}
