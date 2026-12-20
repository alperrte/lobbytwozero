package com.ltz.hardware.domain.entity;

import com.ltz.hardware.domain.enums.HardwareReviewReportReason;
import com.ltz.hardware.domain.enums.HardwareReviewReportStatus;
import com.ltz.hardware.domain.exception.HardwareConflictException;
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
 * Yoruma yapılan şikâyet ({@code hardware_review_reports} tablosu). {@code outboxEventId} bu
 * şikâyetin moderasyon outbox olayına işaret eder; neden ve açıklama oluşturulduktan sonra
 * değişmez, durum yalnız PENDING iken bir kez sonuçlandırılır.
 */
@Entity
@Table(name = "hardware_review_reports")
@Getter
public class HardwareReviewReport {
    /** Şikâyet açıklaması üst sınırı; {@code details} kolonu ve DTO details alanıyla aynıdır. */
    public static final int DETAILS_MAX_LENGTH = 500;

    @Id private UUID id;
    @Column(name = "review_id", nullable = false, updatable = false) private UUID reviewId;
    @Column(name = "reporter_id", nullable = false, updatable = false) private UUID reporterId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 32) private HardwareReviewReportReason reason;
    @Column(updatable = false, length = DETAILS_MAX_LENGTH) private String details;
    @Column(name = "outbox_event_id") private UUID outboxEventId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16) private HardwareReviewReportStatus status;
    @Column(name = "resolved_at") private Instant resolvedAt;
    @Version private Long version;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;

    protected HardwareReviewReport() { }

    /**
     * Açıklama verilmediyse (null) boş bırakılır; verilmişse boş metin olamaz ({@link HardwareReviewText#clean}
     * reddeder). Bu, HardwareDealReport'taki boşluğu null'a çeviren davranıştan farklıdır; DTO
     * {@code @Size(min = 1)} ile uyumludur.
     */
    public HardwareReviewReport(UUID id, UUID reviewId, UUID reporterId,
            HardwareReviewReportReason reason, String details, UUID outboxEventId) {
        this.id = Objects.requireNonNull(id);
        this.reviewId = Objects.requireNonNull(reviewId);
        this.reporterId = Objects.requireNonNull(reporterId);
        this.reason = Objects.requireNonNull(reason);
        this.details = details == null ? null : HardwareReviewText.clean(details, DETAILS_MAX_LENGTH);
        this.outboxEventId = Objects.requireNonNull(outboxEventId);
        status = HardwareReviewReportStatus.PENDING;
        createdAt = Instant.now();
    }

    /** İçerik kaldırıldığı için bekleyen raporu sonuçlandırır. */
    public void resolve() { close(HardwareReviewReportStatus.RESOLVED); }

    /** Bekleyen raporu reddeder; içerik değişmez. */
    public void dismiss() { close(HardwareReviewReportStatus.DISMISSED); }

    /** Sonuçlanmış rapor yeniden değiştirilemez. */
    private void close(HardwareReviewReportStatus result) {
        if (status != HardwareReviewReportStatus.PENDING) throw new HardwareConflictException();
        status = result;
        resolvedAt = Instant.now();
    }
}
