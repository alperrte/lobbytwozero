package com.ltz.community.api.dto.response;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.ltz.community.domain.enums.ReportReason;
import com.ltz.community.domain.enums.ReportTarget;

/**
 * Moderasyon kuyruğunda bir içerik: rapor sayısı, neden dağılımı ve kısa önizleme. Raporlayanların kimliği yanıta
 * yazılmaz. İçerik bulunamazsa ({@code targetStatus} null) yalnız rapor bilgisi döner.
 */
public record AdminReportGroupResponse(
		ReportTarget targetType,
		UUID targetId,
		UUID postId,
		UUID authorId,
		String targetStatus,
		String preview,
		long reportCount,
		Map<ReportReason, Long> reasons,
		Instant firstReportedAt,
		Instant lastReportedAt) {
}
