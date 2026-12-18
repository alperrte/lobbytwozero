package com.ltz.hardware.api.dto.response;

import java.math.BigDecimal;
import java.util.List;

/** Ürün yorumları sayfası ve görünür yorumların puan özeti. */
public record HardwareReviewPageResponse(List<HardwareReviewResponse> items, int page, int size,
        long totalElements, int totalPages, RatingSummary summary) {
    /** Puan verilmiş görünür yorumların sayısı ve ortalaması. */
    public record RatingSummary(long ratedReviews, BigDecimal averageRating) { }
}
