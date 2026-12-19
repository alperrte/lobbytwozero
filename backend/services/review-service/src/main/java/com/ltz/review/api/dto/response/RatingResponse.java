package com.ltz.review.api.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record RatingResponse(UUID gameId, BigDecimal rating, long version, Instant createdAt, Instant updatedAt) {}
