package com.ltz.community.api.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.ltz.community.domain.enums.ReportReason;
import com.ltz.community.domain.enums.ReportStatus;

/** Moderatöre gösterilen rapor; raporlayanın kimliği yazılmaz. */
public record AdminReportResponse(UUID id, ReportReason reason, String detail, ReportStatus status, Instant createdAt) {
}
