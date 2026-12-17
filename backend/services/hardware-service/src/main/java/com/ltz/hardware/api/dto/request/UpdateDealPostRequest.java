package com.ltz.hardware.api.dto.request;

import com.ltz.hardware.domain.enums.DealCategory;
import com.ltz.hardware.domain.enums.DealCurrency;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

/** Kampanya gönderisini günceller; {@code postVersion} iyimser kilit içindir. Sahiplik serviste doğrulanır. */
public record UpdateDealPostRequest(@NotNull @PositiveOrZero Long postVersion, @NotNull DealCategory category,
        @NotBlank @Size(max = 160) String title, @NotBlank @Size(max = 5000) String body,
        @Size(max = 80) String sourceName, @Size(max = 2048) String sourceUrl,
        @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal oldPrice,
        @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal newPrice,
        DealCurrency currency, Instant endsAt) { }
