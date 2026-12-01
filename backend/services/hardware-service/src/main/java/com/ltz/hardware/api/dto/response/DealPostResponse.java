package com.ltz.hardware.api.dto.response;

import com.ltz.hardware.domain.enums.DealCategory;
import com.ltz.hardware.domain.enums.DealContentStatus;
import com.ltz.hardware.domain.enums.DealCurrency;
import com.ltz.hardware.domain.enums.DealVoteDirection;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Prices and links are user supplied and unverified; the author id is never exposed, only {@code mine}.
 * {@code viewerVoted} is true only for an upvote; {@code viewerVote} carries the direction (null without a vote).
 * {@code image} is null for posts without an image (all legacy posts); the bytes live at {@code /deal-posts/{id}/image}.
 */
public record DealPostResponse(UUID id, DealCategory category, String title, String body, String sourceName,
        String sourceUrl, BigDecimal oldPrice, BigDecimal newPrice, DealCurrency currency, Instant endsAt,
        boolean expired, DealContentStatus status, int upvoteCount, int downvoteCount, int commentCount,
        boolean viewerVoted, DealVoteDirection viewerVote, boolean mine, Long version, Instant createdAt, Instant updatedAt, DealImageInfo image) { }
