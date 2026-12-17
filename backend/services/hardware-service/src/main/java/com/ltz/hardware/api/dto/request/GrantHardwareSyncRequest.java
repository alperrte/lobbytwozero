package com.ltz.hardware.api.dto.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.UUID;

/** Senkronizasyon izni verme: açık onay ({@code accepted=true}) ve izin verilecek cihaz zorunludur. */
public record GrantHardwareSyncRequest(@NotNull @PositiveOrZero Long profileVersion,
        @NotNull UUID deviceId, @NotNull @AssertTrue Boolean accepted) { }
