package com.ltz.content.api.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.ltz.content.domain.enums.ReportReason;
import com.ltz.content.domain.enums.ReportStatus;
import com.ltz.content.domain.enums.ReportTargetType;

/** Oluşturulan rapor. Hedefin yazarı ve diğer raporlayanlar dönmez. */
public record ReportResponse(UUID id, ReportTargetType targetType, UUID targetId, UUID contentId, ReportReason reason,
		ReportStatus status, Instant createdAt) {
}
