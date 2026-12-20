package com.ltz.community.domain.enums;

/**
 * Akış kapsamı. {@code ALL}: genel gönderiler ve görünür forumların konuları (takip edilsin edilmesin).
 * {@code FOLLOWING}: yalnız çağıranın takip ettiği görünür forumların konuları (oturum gerekir).
 */
public enum FeedScope {
	ALL,
	FOLLOWING
}
