package com.ltz.hardware.api.dto.request;

import com.ltz.hardware.domain.enums.ComponentCategory;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Set;
import java.util.UUID;

/** Katalog ürünü oluşturma; markalar aktif olmalıdır, gerekçe denetim kaydına yazılır. */
public record CreateHardwareProductRequest(
        @NotNull ComponentCategory category,
        @NotBlank @Size(max = 160) @Pattern(regexp = "[^\\p{Cntrl}<>]+") String model,
        @Size(max = 100) Set<@NotNull UUID> brandIds,
        @Valid SpecificationsRequest specifications,
        @NotBlank @Size(max = 500) @Pattern(regexp = "[^\\p{Cntrl}<>]+") String reason) { }
