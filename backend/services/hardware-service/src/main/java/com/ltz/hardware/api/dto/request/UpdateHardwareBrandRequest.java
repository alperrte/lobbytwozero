package com.ltz.hardware.api.dto.request;

import com.ltz.hardware.domain.entity.HardwareBrand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** Marka yeniden adlandırma; iyimser kilit sürümü ve denetim gerekçesi ister. */
public record UpdateHardwareBrandRequest(
        @NotNull @PositiveOrZero Long version,
        @NotBlank @Size(max = HardwareBrand.NAME_MAX_LENGTH) @Pattern(regexp = RequestText.SAFE_TEXT) String name,
        @NotBlank @Size(max = RequestText.AUDIT_REASON_MAX_LENGTH) @Pattern(regexp = RequestText.SAFE_TEXT) String reason) { }
