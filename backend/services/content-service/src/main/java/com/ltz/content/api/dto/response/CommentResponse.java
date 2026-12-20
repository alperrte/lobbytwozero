package com.ltz.content.api.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.ltz.content.domain.enums.CommentStatus;

/**
 * Haber yorumu. {@code status} {@code VISIBLE} değilse {@code body} ve {@code authorId} null döner (silinmiş ya da kaldırılmış
 * yorum yalnız görünür yanıtları varsa yer tutucu olarak listelenir). {@code parentId} kök yorumu gösterir.
 */
public record CommentResponse(UUID id, UUID contentId, UUID parentId, UUID authorId, String body, CommentStatus status,
		Instant createdAt) {
}
