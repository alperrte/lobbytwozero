package com.ltz.hardware.api.dto.request;

import com.ltz.hardware.domain.entity.HardwareCampaign;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Oluşturmada {@code productId} verilir, sürüm verilmez; güncellemede sürüm verilir, ürün değiştirilemez. */
public record SaveHardwareCampaignRequest(
        UUID productId,
        @PositiveOrZero Long version,
        @NotBlank @Size(max = HardwareCampaign.TITLE_MAX_LENGTH) @Pattern(regexp = RequestText.SAFE_TEXT) String title,
        @NotBlank @Size(max = HardwareCampaign.SOURCE_NAME_MAX_LENGTH) @Pattern(regexp = RequestText.SAFE_TEXT)
        String sourceName,
        @NotBlank @Size(max = HardwareCampaign.SOURCE_URL_MAX_LENGTH) String sourceUrl,
        @NotNull @DecimalMin(value = "0.00", inclusive = false) @Digits(integer = HardwareCampaign.PRICE_INTEGER_DIGITS,
                fraction = HardwareCampaign.PRICE_SCALE) BigDecimal originalPrice,
        @NotNull @DecimalMin(value = "0.00", inclusive = false) @Digits(integer = HardwareCampaign.PRICE_INTEGER_DIGITS,
                fraction = HardwareCampaign.PRICE_SCALE) BigDecimal salePrice,
        @NotNull @Pattern(regexp = SaveHardwareCampaignRequest.CURRENCY_CODE_PATTERN) String currency,
        @NotNull Instant startsAt,
        @NotNull Instant endsAt,
        @NotNull Instant observedAt,
        @NotBlank @Size(max = RequestText.AUDIT_REASON_MAX_LENGTH) @Pattern(regexp = RequestText.SAFE_TEXT) String reason) {
    /** Üç büyük harften oluşan ISO 4217 para birimi kodu (ör. TRY). */
    public static final String CURRENCY_CODE_PATTERN = "[A-Z]{3}";
}
