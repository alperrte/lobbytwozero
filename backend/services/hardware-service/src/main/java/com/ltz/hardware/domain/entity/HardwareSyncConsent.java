package com.ltz.hardware.domain.entity;

import com.ltz.hardware.domain.exception.HardwareConflictException;
import com.ltz.hardware.domain.exception.HardwareNotFoundException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;

/**
 * Profilin masaüstü cihazından senkronizasyon izni ({@code hardware_sync_consents} tablosu).
 * {@code generation} her yeni izinde değişir;
 * eski izne ait istekler bu yüzden reddedilir. {@code lastSequence} ve {@code lastCapturedAt}
 * geri sarmayı (tekrar/eski paket) engeller.
 */
@Entity
@Table(name = "hardware_sync_consents")
@Getter
public class HardwareSyncConsent {
    /** Aktif izin durumu; {@code status} kolonu serbest metin olduğundan sabitlerle yönetilir. */
    private static final String GRANTED = "GRANTED";
    /** İptal edilmiş izin durumu. */
    private static final String REVOKED = "REVOKED";
    @Id private UUID id;
    @Column(name = "profile_id", nullable = false, updatable = false) private UUID profileId;
    @Column(name = "device_id", nullable = false) private UUID deviceId;
    @Column(nullable = false) private UUID generation;
    @Column(nullable = false, length = 16) private String status;
    @Column(name = "granted_at", nullable = false) private Instant grantedAt;
    @Column(name = "revoked_at") private Instant revokedAt;
    @Column(name = "last_sequence", nullable = false) private long lastSequence;
    @Column(name = "last_captured_at") private Instant lastCapturedAt;
    @Column(name = "last_synced_at") private Instant lastSyncedAt;
    @Version private Long version;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    protected HardwareSyncConsent() { }

    /** Profil için ilk izni verir (GRANTED). */
    public HardwareSyncConsent(UUID profileId, UUID deviceId) {
        this.id = UUID.randomUUID();
        this.profileId = Objects.requireNonNull(profileId);
        createdAt = Instant.now();
        grant(deviceId);
    }

    /**
     * Yeni izin verir: yeni generation üretir, sıra ve zaman sayaçlarını sıfırlar. İzin zaten
     * aktifse çakışma sayılır. İptal edilmiş izin aynı satır üzerinde yeniden verilebilir; yeni
     * generation, eski izinle üretilmiş istekleri geçersiz kılar.
     */
    public void grant(UUID deviceId) {
        if (GRANTED.equals(status)) throw new HardwareConflictException();
        this.deviceId = Objects.requireNonNull(deviceId);
        generation = UUID.randomUUID();
        status = GRANTED;
        grantedAt = Instant.now();
        revokedAt = null;
        lastSequence = 0;
        lastCapturedAt = null;
        lastSyncedAt = null;
        updatedAt = grantedAt;
    }

    /**
     * İzni iptal eder. Durum denetimi yoktur: zaten iptal edilmişse {@code revokedAt} yeniden
     * yazılır.
     */
    public void revoke() {
        status = REVOKED;
        revokedAt = Instant.now();
        updatedAt = revokedAt;
    }

    /**
     * Cihaz izin verilen cihaz değilse bulunamadı, izin iptal edilmişse ya da generation
     * uyuşmuyorsa çakışma fırlatır.
     */
    public void requireGrant(UUID device, UUID expectedGeneration) {
        if (!deviceId.equals(device)) throw new HardwareNotFoundException();
        if (!GRANTED.equals(status) || !generation.equals(expectedGeneration)) throw new HardwareConflictException();
    }

    /**
     * Başarılı senkronizasyondan sonra sayaçları ilerletir. Sıra numarası kesin artmalı ve
     * tarama zamanı geriye gitmemelidir; aksi hâlde (tekrar/eski paket) çakışma fırlatılır.
     * {@code updatedAt} UpdateInstant ile değil doğrudan {@code appliedAt} olur; çağıran servis
     * saati verir.
     */
    public void advance(long sequence, Instant capturedAt, Instant appliedAt) {
        if (!GRANTED.equals(status) || sequence <= lastSequence ||
                (lastCapturedAt != null && capturedAt.isBefore(lastCapturedAt))) throw new HardwareConflictException();
        lastSequence = sequence;
        lastCapturedAt = capturedAt;
        lastSyncedAt = appliedAt;
        updatedAt = appliedAt;
    }
}
