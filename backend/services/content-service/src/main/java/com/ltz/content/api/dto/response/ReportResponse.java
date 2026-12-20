package com.ltz.content.api.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.ltz.content.domain.enums.ReportReason;
import com.ltz.content.domain.enums.ReportStatus;
import com.ltz.content.domain.enums.ReportTargetType;

/**
 * {@code POST /contents/{id}/reports} ve {@code .../comments/{commentId}/reports} yanıtı: oluşturulan rapor. Hedefin yazarı
 * ve diğer raporlayanlar dönmez; yeni rapor her zaman {@code OPEN} başlar.
 */
public record ReportResponse(UUID id, ReportTargetType targetType, UUID targetId, UUID contentId, ReportReason reason,
		ReportStatus status, Instant createdAt) {
}
