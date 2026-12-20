package com.ltz.hardware.api.dto.response;

import com.ltz.hardware.domain.enums.DealCategory;
import com.ltz.hardware.domain.enums.DealContentStatus;
import com.ltz.hardware.domain.enums.DealCurrency;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Moderatör için kampanya gönderisi ve sayfalı raporları. Silinen gönderide içerik alanları null'dır;
 * {@code image} null ise görsel yoktur.
 */
public record HardwareDealModerationDetailResponse(UUID id, DealCategory category, String title, String body,
        String sourceName, String sourceUrl, BigDecimal oldPrice, BigDecimal newPrice, DealCurrency currency,
        Instant endsAt, DealContentStatus status, UUID authorId, DealImageInfo image, Instant createdAt,
        Instant updatedAt, long version, List<HardwareModerationReportResponse> reports, int page, int size,
        long totalReports, int totalPages) { }
