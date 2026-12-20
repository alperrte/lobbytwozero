package com.ltz.community.api.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.ltz.community.domain.enums.GameContentType;
import com.ltz.community.domain.enums.PostCategory;
import com.ltz.community.domain.enums.PostStatus;

/** Yazma uçlarının (oluşturma, düzenleme, bağlantı) yanıtı: sayaçsız temel gönderi alanları; okuma görünümü {@link PostViewResponse}'tur. */
public record PostResponse(
		UUID id,
		UUID authorId,
		UUID gameId,
		UUID forumId,
		PostCategory category,
		String body,
		PostStatus status,
		Instant createdAt,
		Instant updatedAt,
		GameContentType contentType,
		String title) {
}
