package com.ltz.hardware.api.dto.request;

import com.ltz.hardware.domain.entity.HardwareBrand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Katalog markası oluşturma; ad ve denetim gerekçesi kontrol karakteri ve açı parantezi içeremez. */
public record CreateHardwareBrandRequest(
        @NotBlank @Size(max = HardwareBrand.NAME_MAX_LENGTH) @Pattern(regexp = RequestText.SAFE_TEXT) String name,
        @NotBlank @Size(max = RequestText.AUDIT_REASON_MAX_LENGTH) @Pattern(regexp = RequestText.SAFE_TEXT) String reason) { }
