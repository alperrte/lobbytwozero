package com.ltz.hardware.api.dto.request;

import com.ltz.hardware.domain.enums.CaseColor;
import com.ltz.hardware.domain.enums.DeviceType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** Profil güncelleme; {@code profileVersion} iyimser kilit içindir, {@code caseColor} verilmezse mevcut renk korunur. */
public record UpdateHardwareProfileRequest(
        @NotNull @PositiveOrZero Long profileVersion,
        @NotBlank @Size(max = 100) @Pattern(regexp = "[^\\p{Cntrl}<>]*") String name,
        @NotNull DeviceType deviceType,
        CaseColor caseColor) { }
