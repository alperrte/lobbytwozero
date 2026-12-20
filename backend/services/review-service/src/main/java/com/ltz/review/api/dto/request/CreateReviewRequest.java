package com.ltz.review.api.dto.request;

import com.ltz.review.domain.entity.ReviewTextLimits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateReviewRequest(@NotBlank @Size(max = ReviewTextLimits.MAX_BODY_LENGTH) String body) {}
