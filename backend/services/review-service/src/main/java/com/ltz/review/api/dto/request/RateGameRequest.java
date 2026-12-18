package com.ltz.review.api.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** LTZ puanı: 0,5 ile 10 arası, 0,5 adımlı (10 yıldız, buçuk yıldız dahil). Adım denetimi serviste yapılır. */
public record RateGameRequest(@NotNull @DecimalMin("0.5") @DecimalMax("10") @Digits(integer = 2, fraction = 2) BigDecimal rating) {}
