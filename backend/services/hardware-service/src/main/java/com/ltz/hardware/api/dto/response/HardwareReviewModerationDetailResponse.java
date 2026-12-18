package com.ltz.hardware.api.dto.response;

import java.util.List;

/** Moderatör görünümü: yorum ve ona yapılmış şikayetlerin sayfası. */
public record HardwareReviewModerationDetailResponse(HardwareReviewResponse review,
        List<HardwareReviewReportResponse> reports, int page, int size, long totalReports, int totalPages) { }
