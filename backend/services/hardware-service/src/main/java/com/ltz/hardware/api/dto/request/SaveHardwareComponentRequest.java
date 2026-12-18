package com.ltz.hardware.api.dto.request;

import com.ltz.hardware.domain.entity.HardwareComponent;
import com.ltz.hardware.domain.enums.ComponentCategory;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Bileşen ekleme/güncelleme. {@code productId} verilirse katalog seçimidir ve model/marka adı verilemez;
 * verilmezse elle giriştir. {@code profileVersion} iyimser kilit içindir.
 */
public record SaveHardwareComponentRequest(
        @NotNull @PositiveOrZero Long profileVersion,
        @NotNull ComponentCategory category,
        UUID productId, UUID brandId,
        @Size(max = HardwareComponent.MODEL_NAME_MAX_LENGTH) @Pattern(regexp = RequestText.SAFE_TEXT) String modelName,
        @Size(max = HardwareComponent.BRAND_NAME_MAX_LENGTH) @Pattern(regexp = RequestText.SAFE_TEXT) String brandName,
        @NotNull @Min(HardwareComponent.MIN_QUANTITY) @Max(HardwareComponent.MAX_QUANTITY)
        Integer quantity,
        @Valid SpecificationsRequest specifications) { }
