package com.ltz.hardware.api.dto.response;

import com.ltz.hardware.domain.enums.DealCategory;
import com.ltz.hardware.domain.enums.DealContentStatus;
import com.ltz.hardware.domain.enums.DealCurrency;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Prices and links are user supplied and unverified; the author id is never exposed, only {@code mine}. */
public record DealPostResponse(UUID id, DealCategory category, String title, String body, String sourceName,
        String sourceUrl, BigDecimal oldPrice, BigDecimal newPrice, DealCurrency currency, Instant endsAt,
        boolean expired, DealContentStatus status, int upvoteCount, int commentCount, boolean viewerVoted,
        boolean mine, Long version, Instant createdAt, Instant updatedAt) { }
