package com.ltz.hardware.api.dto.request;

import com.ltz.hardware.domain.entity.HardwareDealPost;
import com.ltz.hardware.domain.enums.DealCategory;
import com.ltz.hardware.domain.enums.DealCurrency;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

/** Yazar kimliği gövdede yoktur; her zaman doğrulanmış kullanıcıdan alınır. */
public record CreateDealPostRequest(@NotNull DealCategory category,
        @NotBlank @Size(max = HardwareDealPost.TITLE_MAX_LENGTH) String title,
        @NotBlank @Size(max = HardwareDealPost.BODY_MAX_LENGTH) String body,
        @Size(max = HardwareDealPost.SOURCE_NAME_MAX_LENGTH) String sourceName,
        @Size(max = HardwareDealPost.SOURCE_URL_MAX_LENGTH) String sourceUrl,
        @DecimalMin("0") @Digits(integer = HardwareDealPost.PRICE_INTEGER_DIGITS,
                fraction = HardwareDealPost.PRICE_SCALE) BigDecimal oldPrice,
        @DecimalMin("0") @Digits(integer = HardwareDealPost.PRICE_INTEGER_DIGITS,
                fraction = HardwareDealPost.PRICE_SCALE) BigDecimal newPrice,
        DealCurrency currency, Instant endsAt) { }
