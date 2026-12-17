package com.ltz.hardware.api.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.UUID;

/**
 * Cihazdan gelen senkronizasyon: istemcinin bildiği profil sürümü, izin kuşağı ve kesin artan sıra numarası
 * ile tarama. Tekrar/eski paketler sıra numarası kontrolünde reddedilir.
 */
public record ApplyHardwareSyncRequest(@NotNull @PositiveOrZero Long profileVersion,
        @NotNull UUID consentGeneration, @NotNull @Positive Long sequence,
        @NotNull @Valid HardwareScanRequest scan) { }
