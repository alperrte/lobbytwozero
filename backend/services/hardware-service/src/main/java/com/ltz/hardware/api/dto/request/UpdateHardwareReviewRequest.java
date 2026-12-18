package com.ltz.hardware.api.dto.request;

import com.ltz.hardware.domain.entity.HardwareReview;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Yorum güncelleme; {@code reviewVersion} iyimser kilit içindir. */
public record UpdateHardwareReviewRequest(@NotNull @PositiveOrZero Long reviewVersion,
        @NotBlank @Size(max = HardwareReview.BODY_MAX_LENGTH) String body, @HalfStepRating BigDecimal rating) { }
