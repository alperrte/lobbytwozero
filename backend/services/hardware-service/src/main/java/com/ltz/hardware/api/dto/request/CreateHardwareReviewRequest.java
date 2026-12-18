package com.ltz.hardware.api.dto.request;

import com.ltz.hardware.domain.entity.HardwareReview;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Yeni yorum; puan isteğe bağlıdır ve yarım adımlıdır (0,5 aralıkla). */
public record CreateHardwareReviewRequest(@NotBlank @Size(max = HardwareReview.BODY_MAX_LENGTH) String body,
        @HalfStepRating BigDecimal rating) { }
