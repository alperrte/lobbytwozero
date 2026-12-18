package com.ltz.hardware.api.dto.request;

import com.ltz.hardware.domain.enums.ComponentCategory;
import com.ltz.hardware.domain.entity.HardwareComponent;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Taramadaki tek bileşen; {@code componentKey} senkronizasyonda aynı bileşeni yeniden eşleştirmek için kullanılır.
 */
public record ScannedHardwareComponentRequest(@NotNull UUID componentKey,
        @NotNull ComponentCategory category,
        @NotBlank @Size(max = HardwareComponent.MODEL_NAME_MAX_LENGTH) String modelName,
        @Size(min = 1, max = HardwareComponent.BRAND_NAME_MAX_LENGTH) String brandName,
        @NotNull @Min(HardwareComponent.MIN_QUANTITY) @Max(HardwareComponent.MAX_QUANTITY) Integer quantity,
        @Valid SpecificationsRequest specifications) { }
