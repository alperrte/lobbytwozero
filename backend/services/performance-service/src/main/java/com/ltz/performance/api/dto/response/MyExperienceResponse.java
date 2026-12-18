package com.ltz.performance.api.dto.response;

import com.ltz.performance.domain.entity.PerformanceExperience;
import com.ltz.performance.domain.enums.ExperienceStatus;
import com.ltz.performance.domain.enums.GraphicsPreset;
import java.time.Instant;
import java.util.UUID;

/**
 * Sahibin kendi deneyimi: yayın durumu ve onay zamanını içerir. {@code hardwareProfileId} sahibine döner (yalnız
 * kendi kaydı), herkese açık yanıtlarda yoktur. Sahibin hesap kimliği bu yanıtta döndürülmez (çağıran zaten sahibidir).
 */
public record MyExperienceResponse(UUID id, UUID gameId, String gameTitle, UUID hardwareProfileId,
        HardwareSummaryResponse hardware, String resolution, GraphicsPreset graphicsPreset, double avgFps, String note,
        ExperienceStatus status, Instant consentedAt, Instant publishedAt, Instant createdAt, Instant updatedAt,
        long version) {
    public static MyExperienceResponse from(PerformanceExperience e) {
        return new MyExperienceResponse(e.getId(), e.getGameId(), e.getGameTitle(), e.getHardwareProfileId(),
                HardwareSummaryResponse.from(e.hardware()), e.getResolution(), e.getGraphicsPreset(), e.getAvgFps(),
                e.getNote(), e.getStatus(), e.getConsentedAt(), e.getPublishedAt(), e.getCreatedAt(),
                e.getUpdatedAt(), e.getVersion());
    }
}
