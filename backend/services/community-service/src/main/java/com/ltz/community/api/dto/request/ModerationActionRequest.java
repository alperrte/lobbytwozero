package com.ltz.community.api.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.ltz.community.domain.entity.ModerationAuditEntry;
import com.ltz.community.domain.entity.Post;
import com.ltz.community.domain.enums.ModerationAction;

/** Yönetim paneli moderasyon işlemi: işlem ve zorunlu gerekçe (denetim kaydına yazılır). */
public record ModerationActionRequest(
		@NotNull ModerationAction action,
		@NotNull
		@Size(max = ModerationAuditEntry.REASON_MAX_LENGTH)
		@Pattern(regexp = "\\s*+\\S.*+", flags = Pattern.Flag.DOTALL, message = "must not be blank")
		@Pattern(regexp = Post.BODY_ALLOWED_CHARACTERS, message = "must not contain control characters")
		String reason) {
}
