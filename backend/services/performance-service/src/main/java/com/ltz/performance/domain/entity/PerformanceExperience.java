package com.ltz.performance.domain.entity;

import com.ltz.performance.application.port.HardwareSnapshot;
import com.ltz.performance.domain.enums.ExperienceStatus;
import com.ltz.performance.domain.enums.GraphicsPreset;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;

/**
 * Kullanıcının açık onayıyla yayımladığı oyuncu deneyimi (oyuncu beyanı). Donanım özeti yayın anındaki kopyadır
 * ve sonradan değişmez; yalnız ölçüm değerleri ve not düzenlenebilir.
 */
@Entity
@Table(name = "performance_experiences")
@Getter
public class PerformanceExperience {
    public static final int NOTE_MAX = 500;

    /** Düzenlenebilir alanlar. */
    public record Values(String resolution, GraphicsPreset graphicsPreset, double avgFps, String note) { }

    @Id private UUID id;
    @Column(name = "user_id", nullable = false, updatable = false) private UUID userId;
    @Column(name = "client_request_id", nullable = false, updatable = false) private UUID clientRequestId;
    @Column(name = "game_id", nullable = false, updatable = false) private UUID gameId;
    @Column(name = "game_title", nullable = false, updatable = false, length = 200) private String gameTitle;
    @Column(name = "hardware_profile_id", nullable = false, updatable = false) private UUID hardwareProfileId;
    @Column(name = "cpu_product_id", updatable = false) private UUID cpuProductId;
    @Column(name = "cpu_name", updatable = false, length = 200) private String cpuName;
    @Column(name = "gpu_product_id", updatable = false) private UUID gpuProductId;
    @Column(name = "gpu_name", updatable = false, length = 200) private String gpuName;
    @Column(name = "ram_gb", updatable = false) private Integer ramGb;
    @Column(nullable = false, length = 16) private String resolution;
    @Enumerated(EnumType.STRING) @Column(name = "graphics_preset", nullable = false, length = 16)
    private GraphicsPreset graphicsPreset;
    @Column(name = "avg_fps", nullable = false) private double avgFps;
    @Column(length = NOTE_MAX) private String note;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 16) private ExperienceStatus status;
    @Column(name = "consented_at", nullable = false) private Instant consentedAt;
    @Column(name = "published_at") private Instant publishedAt;
    @Version private Long version;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    protected PerformanceExperience() { }

    /** Deneyimin kimliği: kim, hangi istekle, hangi oyun ve hangi bilgisayar profili için yayımlıyor. */
    public record Origin(UUID userId, UUID clientRequestId, UUID gameId, String gameTitle, UUID hardwareProfileId) { }

    public static PerformanceExperience publish(Origin origin, HardwareSnapshot hardware, Values values, Instant now) {
        var experience = new PerformanceExperience();
        experience.id = UUID.randomUUID();
        experience.userId = Objects.requireNonNull(origin.userId());
        experience.clientRequestId = Objects.requireNonNull(origin.clientRequestId());
        experience.gameId = Objects.requireNonNull(origin.gameId());
        experience.gameTitle = Objects.requireNonNull(origin.gameTitle());
        experience.hardwareProfileId = Objects.requireNonNull(origin.hardwareProfileId());
        experience.cpuProductId = hardware.cpuProductId();
        experience.cpuName = hardware.cpuName();
        experience.gpuProductId = hardware.gpuProductId();
        experience.gpuName = hardware.gpuName();
        experience.ramGb = hardware.ramGb();
        experience.status = ExperienceStatus.PUBLISHED;
        experience.consentedAt = now;
        experience.publishedAt = now;
        experience.createdAt = now;
        experience.apply(values, now);
        return experience;
    }

    public boolean isPublished() { return status == ExperienceStatus.PUBLISHED; }

    public Values values() { return new Values(resolution, graphicsPreset, avgFps, note); }

    public HardwareSnapshot hardware() { return new HardwareSnapshot(cpuProductId, cpuName, gpuProductId, gpuName, ramGb); }

    /** Değişen bir şey varsa {@code true}. */
    public boolean replace(Values values, Instant now) {
        if (values().equals(values)) return false;
        apply(values, now);
        return true;
    }

    /** Yayından kaldırır; zaten kaldırılmışsa {@code false}. */
    public boolean unpublish(Instant now) {
        if (!isPublished()) return false;
        status = ExperienceStatus.UNPUBLISHED;
        publishedAt = null;
        updatedAt = now;
        return true;
    }

    /** Açık yeni onayla tekrar yayımlar; zaten yayındaysa {@code false}. */
    public boolean republish(Instant now) {
        if (isPublished()) return false;
        status = ExperienceStatus.PUBLISHED;
        consentedAt = now;
        publishedAt = now;
        updatedAt = now;
        return true;
    }

    private void apply(Values values, Instant now) {
        resolution = values.resolution();
        graphicsPreset = values.graphicsPreset();
        avgFps = values.avgFps();
        note = values.note();
        updatedAt = now;
    }
}
