package com.ltz.hardware.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * Katalog kaydını arşivler; iyimser kilit sürümü ve denetim kaydı için gerekçe (kontrol karakteri ve açı parantezi
 * içermez) ister.
 */
public record ArchiveCatalogEntryRequest(
        @NotNull @PositiveOrZero Long version,
        @NotBlank @Size(max = RequestText.AUDIT_REASON_MAX_LENGTH) @Pattern(regexp = RequestText.SAFE_TEXT) String reason) { }
