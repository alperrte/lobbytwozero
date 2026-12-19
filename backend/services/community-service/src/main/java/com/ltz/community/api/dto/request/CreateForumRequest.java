package com.ltz.community.api.dto.request;

import java.util.UUID;

import com.ltz.community.domain.entity.Forum;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * {@code gameId} zorunludur: yeni forum her zaman bir LTZ oyununa bağlanır, oyun katalogda doğrulanır. Bu kuraldan önce
 * açılmış oyunsuz forumlar geçerli kalır (yalnız yeni oluşturma etkilenir). Bir oyunun en fazla bir forumu olur (V187). {@code slug} isteğe bağlıdır: verilmezse başlıktan benzersiz olarak üretilir; verilirse aynen
 * kullanılır (çakışırsa 409). Sonradan değişmez.
 */
public record CreateForumRequest(
		@Size(min = 3, max = 80)
		@Pattern(regexp = Forum.SLUG_PATTERN, message = "must contain lowercase letters, digits and single hyphens only")
		String slug,
		@NotBlank
		@Size(max = Forum.TITLE_MAX_LENGTH)
		@Pattern(regexp = Forum.TEXT_ALLOWED_CHARACTERS, message = "must not contain control characters")
		String title,
		@Size(max = Forum.DESCRIPTION_MAX_LENGTH)
		@Pattern(regexp = Forum.TEXT_ALLOWED_CHARACTERS, message = "must not contain control characters")
		String description,
		@NotNull
		UUID gameId) {
}
