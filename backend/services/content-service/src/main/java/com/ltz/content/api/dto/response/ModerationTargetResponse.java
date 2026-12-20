package com.ltz.content.api.dto.response;

import java.util.UUID;

import com.ltz.content.domain.enums.ContentType;
import com.ltz.content.domain.enums.ReportTargetType;

/**
 * Moderatörün rapor vakasında gördüğü hedef (yalnız {@code MODERATOR}/{@code ADMIN}). Kaldırılmış hedefin metni de gösterilir
 * ki geri alma kararı verilebilsin; yazarınca silinmiş yorumun metni yoktur ({@code body} null).
 */
public record ModerationTargetResponse(ReportTargetType targetType, UUID targetId, UUID contentId, ContentType contentType,
		String title, String body, String status, UUID authorId) {
}
