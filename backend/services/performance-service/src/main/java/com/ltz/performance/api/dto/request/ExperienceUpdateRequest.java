package com.ltz.performance.api.dto.request;

import com.ltz.performance.domain.entity.PerformanceExperience;
import com.ltz.performance.domain.enums.GraphicsPreset;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Sahibin düzenleyebildiği alanlar; oyun ve donanım özeti değişmez. */
public record ExperienceUpdateRequest(
        @NotNull @Pattern(regexp = "^\\d{3,5}x\\d{3,5}$") String resolution,
        @NotNull GraphicsPreset graphicsPreset,
        @NotNull @DecimalMin(value = "0", inclusive = false) @DecimalMax("1000") Double avgFps,
        @Size(max = PerformanceExperience.NOTE_MAX) String note) {
    public PerformanceExperience.Values toValues() {
        return new PerformanceExperience.Values(resolution, graphicsPreset, avgFps, clean(note));
    }

    /** Kontrol karakterleri atılır, kenar boşlukları kırpılır; boş not "girilmedi" demektir. */
    static String clean(String note) {
        if (note == null) return null;
        var cleaned = note.replaceAll("[\\p{Cntrl}&&[^\\n]]", "").strip();
        return cleaned.isEmpty() ? null : cleaned;
    }
}
