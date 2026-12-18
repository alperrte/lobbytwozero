package com.ltz.hardware.api.dto.request;

import com.ltz.hardware.domain.entity.HardwareReviewReport;
import com.ltz.hardware.domain.enums.HardwareReviewReportReason;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Yorum şikayeti: neden zorunlu, ayrıntı verilirse en az 1 en fazla 500 karakterdir. */
public record CreateHardwareReviewReportRequest(@NotNull HardwareReviewReportReason reason,
        @Size(min = 1, max = HardwareReviewReport.DETAILS_MAX_LENGTH) String details) { }
