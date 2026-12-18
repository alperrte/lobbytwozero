package com.ltz.hardware.api.dto.request;

import com.ltz.hardware.domain.entity.HardwareProduct;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.Set;
import java.util.UUID;

/** Katalog ürünü güncelleme; iyimser kilit sürümü ve denetim gerekçesi ister. */
public record UpdateHardwareProductRequest(
        @NotNull @PositiveOrZero Long version,
        @NotBlank @Size(max = HardwareProduct.MODEL_MAX_LENGTH) @Pattern(regexp = RequestText.SAFE_TEXT) String model,
        @Size(max = HardwareProduct.MAX_BRANDS) Set<@NotNull UUID> brandIds,
        @Valid SpecificationsRequest specifications,
        @NotBlank @Size(max = RequestText.AUDIT_REASON_MAX_LENGTH) @Pattern(regexp = RequestText.SAFE_TEXT) String reason) { }
