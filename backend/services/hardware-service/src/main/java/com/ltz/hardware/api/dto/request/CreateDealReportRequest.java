package com.ltz.hardware.api.dto.request;

import com.ltz.hardware.domain.entity.HardwareDealReport;
import com.ltz.hardware.domain.enums.DealReportReason;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Kampanya gönderisi veya yorumu için şikayet: neden zorunlu, ayrıntı isteğe bağlıdır. */
public record CreateDealReportRequest(@NotNull DealReportReason reason,
        @Size(max = HardwareDealReport.DETAILS_MAX_LENGTH) String details) { }
