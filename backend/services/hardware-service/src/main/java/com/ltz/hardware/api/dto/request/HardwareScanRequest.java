package com.ltz.hardware.api.dto.request;

import com.ltz.hardware.domain.entity.HardwareScan;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/** Cihaz taraması: yalnız şema sürümü {@value HardwareScan#SCHEMA_VERSION} desteklenir, tarama zamanı ve
 * 1-{@value HardwareScan#MAX_COMPONENTS} bileşen taşır. */
public record HardwareScanRequest(@NotNull @Min(HardwareScan.SCHEMA_VERSION) @Max(HardwareScan.SCHEMA_VERSION) Integer schemaVersion,
        @NotNull Instant capturedAt,
        @NotNull @Size(min = 1, max = HardwareScan.MAX_COMPONENTS) List<@NotNull @Valid ScannedHardwareComponentRequest> components) { }
