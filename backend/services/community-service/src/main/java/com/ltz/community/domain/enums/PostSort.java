package com.ltz.community.domain.enums;

/**
 * Akış sıralama ölçütleri (allowlist; SQL'e kullanıcı metni girmez). Zaman yönleri: {@code NEWEST} (yeniden eskiye),
 * {@code OLDEST}. Sayaç ölçütleri azalan sıralanır: {@code POPULAR} popülerlik skoru ({@code like_count + comment_count}),
 * {@code MOST_LIKED} yukarı oy sayısı ({@code like_count}), {@code MOST_REPOSTED} görünür repost sayısı
 * ({@code repost_count}). Birden fazla ölçüt öncelik sırasıyla verilebilir (bkz. {@code FeedOrder}).
 */
public enum PostSort {
	NEWEST,
	OLDEST,
	POPULAR,
	MOST_LIKED,
	MOST_REPOSTED;

	/** Zaman yönü mü (NEWEST/OLDEST)? Bir sıralamada en çok biri bulunur. */
	public boolean isTimeDirection() {
		return this == NEWEST || this == OLDEST;
	}
}
