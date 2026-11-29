package com.ltz.hardware.api.dto.request;

import com.ltz.hardware.domain.enums.DealReportReason;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateDealReportRequest(@NotNull DealReportReason reason, @Size(max = 500) String details) { }
