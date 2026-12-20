package com.ltz.content.api.dto.request;

import java.util.UUID;

import com.ltz.content.domain.entity.ContentComment;
import com.ltz.content.domain.entity.ContentTranslation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Habere yorum ya da yanıt. Düz metin (en çok 2000 karakter; satır sonu ve sekme dışında kontrol karakteri yok).
 * {@code parentId} yanıtlanan yorumdur; yanıt her zaman kök yorumun altına yerleşir (tek seviye).
 * {@code POST /contents/{id}/comments} gövdesidir; yazar token'dan alınır.
 */
public record CreateCommentRequest(
		@NotBlank
		@Size(max = ContentComment.MAX_BODY_LENGTH)
		@Pattern(regexp = ContentTranslation.TEXT_ALLOWED_CHARACTERS, message = "must not contain control characters")
		String body,
		UUID parentId) {
}
