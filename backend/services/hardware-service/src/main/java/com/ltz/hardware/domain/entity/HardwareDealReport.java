package com.ltz.hardware.domain.entity;

import com.ltz.hardware.domain.enums.DealReportReason;
import com.ltz.hardware.domain.enums.DealReportStatus;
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
 * Fırsat gönderisine ya da (commentId doluysa) yoruma yapılan şikâyet
 * ({@code hardware_deal_reports} tablosu). Oluşturulunca PENDING durumundadır; neden ve
 * açıklama değiştirilemez.
 */
@Entity
@Table(name = "hardware_deal_reports")
@Getter
public class HardwareDealReport {
    /** Şikâyet açıklaması üst sınırı; {@code details} kolonu ve DTO details alanıyla aynıdır. */
    public static final int DETAILS_MAX_LENGTH = 500;

    @Id private UUID id;
    @Column(name = "post_id", nullable = false, updatable = false) private UUID postId;
    @Column(name = "comment_id", updatable = false) private UUID commentId;
    @Column(name = "reporter_id", nullable = false, updatable = false) private UUID reporterId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 24) private DealReportReason reason;
    @Column(updatable = false, length = DETAILS_MAX_LENGTH) private String details;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16) private DealReportStatus status;
    /** Gönderi raporunun yönetim kuyruğuna alındığı an; yorum raporlarında null. */
    @Column(name = "queued_at", updatable = false) private Instant queuedAt;
    @Version private Long version;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;

    protected HardwareDealReport() { }

    /** Açıklama isteğe bağlıdır: null ya da boşluktan ibaretse null saklanır (HardwareReviewReport'tan farkı). */
    public HardwareDealReport(UUID postId, UUID commentId, UUID reporterId, DealReportReason reason, String details) {
        id = UUID.randomUUID();
        this.postId = Objects.requireNonNull(postId);
        this.commentId = commentId;
        this.reporterId = Objects.requireNonNull(reporterId);
        this.reason = Objects.requireNonNull(reason);
        this.details = details == null || details.isBlank() ? null : HardwareReviewText.clean(details, DETAILS_MAX_LENGTH);
        status = DealReportStatus.PENDING;
        createdAt = Instant.now();
        // Gönderi raporu, ContentReported olayıyla aynı işlemde yazılır.
        queuedAt = commentId == null ? createdAt : null;
    }

    /** İçerik kaldırıldığı için bekleyen raporu incelenmiş sayar. */
    public void resolve() { close(DealReportStatus.REVIEWED); }

    /** Bekleyen raporu reddeder; içerik değişmez. */
    public void dismiss() { close(DealReportStatus.DISMISSED); }

    /** Sonuçlanmış rapor yeniden değiştirilemez. */
    private void close(DealReportStatus result) {
        if (status != DealReportStatus.PENDING) throw new HardwareConflictException();
        status = result;
    }
}
