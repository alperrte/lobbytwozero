package com.ltz.performance.api.dto.request;

import com.ltz.performance.domain.entity.PerformanceExperience;
import com.ltz.performance.domain.enums.GraphicsPreset;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Tek formla deneyim yayını. {@code clientRequestId} aynı yayının yeniden denenmesini tekilleştirir;
 * {@code consent} açıkça {@code true} olmalıdır. Donanım özeti istemciden alınmaz, sunucu Hardware'den okur.
 */
public record ExperiencePublishRequest(
        @NotNull UUID clientRequestId,
        @NotNull UUID gameId,
        @NotNull UUID hardwareProfileId,
        @NotNull @Pattern(regexp = "^\\d{3,5}x\\d{3,5}$") String resolution,
        @NotNull GraphicsPreset graphicsPreset,
        @NotNull @DecimalMin(value = "0", inclusive = false) @DecimalMax("1000") Double avgFps,
        @Size(max = PerformanceExperience.NOTE_MAX) String note,
        @NotNull Boolean consent) {
    public PerformanceExperience.Values toValues() {
        return new PerformanceExperience.Values(resolution, graphicsPreset, avgFps, ExperienceUpdateRequest.clean(note));
    }
}
