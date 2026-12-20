package com.ltz.review.api.dto.request;

import com.ltz.review.domain.entity.ReviewTextLimits;
import com.ltz.review.domain.enums.ReportReason;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReportReviewRequest(@NotNull ReportReason reason, @Size(max = ReviewTextLimits.MAX_REPORT_DETAIL_LENGTH) String detail) {}
