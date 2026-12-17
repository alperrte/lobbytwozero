package com.ltz.hardware.api.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

/** Tarama önizlemesi; işleme onayı ({@code processingConsent=true}) zorunludur, hiçbir şey kaydedilmez. */
public record PreviewHardwareScanRequest(@NotNull @AssertTrue Boolean processingConsent,
        @NotNull @Valid HardwareScanRequest scan) { }
