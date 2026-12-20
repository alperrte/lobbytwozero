package com.ltz.hardware.api.dto.response;

import java.util.List;

/** Moderatör görünümü: yorum (ürün özetiyle) ve ona yapılmış şikayetlerin sayfası. */
public record HardwareReviewModerationDetailResponse(HardwareReviewResponse review,
        List<HardwareReviewModerationReportResponse> reports, int page, int size, long totalReports, int totalPages) { }
