package com.ltz.hardware.api.dto.response;

import com.ltz.hardware.domain.enums.DealReportReason;
import com.ltz.hardware.domain.enums.DealReportStatus;
import java.time.Instant;
import java.util.UUID;

/** Oluşturulan şikayetin özeti; raporlayan kimliği dönmez. */
public record DealReportResponse(UUID id, DealReportReason reason, DealReportStatus status, Instant createdAt) { }
