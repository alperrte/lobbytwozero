package com.ltz.community.api.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.ltz.community.domain.enums.ReportTarget;

/**
 * Moderatörün içerik görünümü: gizlenmiş içerik de gösterilir; silinmiş içeriğin metni yazılmaz. {@code status}
 * VISIBLE, HIDDEN veya DELETED'dir.
 */
public record AdminTargetResponse(
		ReportTarget targetType,
		UUID targetId,
		UUID postId,
		UUID parentCommentId,
		UUID authorId,
		String status,
		String title,
		String body,
		Instant createdAt,
		Instant updatedAt,
		List<AdminReportResponse> reports,
		List<AdminModerationEntryResponse> history) {
}
