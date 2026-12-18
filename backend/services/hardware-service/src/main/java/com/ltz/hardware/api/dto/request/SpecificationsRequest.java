package com.ltz.hardware.api.dto.request;

import com.ltz.hardware.domain.entity.HardwareSpecifications;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Teknik özellikler; hepsi isteğe bağlıdır, sayısal değerler üst sınırlıdır, metinler kontrol karakteri ve açı
 * parantezi içeremez.
 */
public record SpecificationsRequest(
        @Positive @Max(HardwareSpecifications.CAPACITY_GB_MAX) Integer capacityGb,
        @Positive @Max(HardwareSpecifications.CLOCK_MHZ_MAX) Integer clockMhz,
        @Positive @Max(HardwareSpecifications.CORE_COUNT_MAX) Integer coreCount,
        @Positive @Max(HardwareSpecifications.POWER_WATTS_MAX) Integer powerWatts,
        @Size(max = HardwareSpecifications.TEXT_MAX_LENGTH) @Pattern(regexp = RequestText.SAFE_TEXT) String memoryType,
        @Size(max = HardwareSpecifications.TEXT_MAX_LENGTH) @Pattern(regexp = RequestText.SAFE_TEXT) String socket,
        @Size(max = HardwareSpecifications.TEXT_MAX_LENGTH) @Pattern(regexp = RequestText.SAFE_TEXT) String interfaceType,
        @Size(max = HardwareSpecifications.TEXT_MAX_LENGTH) @Pattern(regexp = RequestText.SAFE_TEXT) String formFactor) { }
