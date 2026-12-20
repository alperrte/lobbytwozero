package com.ltz.hardware.infrastructure.persistence.repository;

import com.ltz.hardware.domain.entity.HardwareDealReport;
import com.ltz.hardware.domain.enums.DealReportStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Fırsat şikayetleri; aynı kullanıcı aynı gönderi veya yorumu bir kez şikayet edebilir. */
public interface HardwareDealReportRepository extends JpaRepository<HardwareDealReport, UUID> {
    boolean existsByPostIdAndReporterIdAndCommentIdIsNull(UUID postId, UUID reporterId);

    boolean existsByCommentIdAndReporterId(UUID commentId, UUID reporterId);

    /** Yorum raporları dışarıda, yalnız gönderinin kendisine yapılan raporlar. */
    Page<HardwareDealReport> findAllByPostIdAndCommentIdIsNull(UUID postId, Pageable pageable);

    List<HardwareDealReport> findAllByPostIdAndCommentIdIsNullAndStatus(UUID postId, DealReportStatus status);

    /** Karar anından sonra gelen raporlar dışarıda kalır. */
    List<HardwareDealReport> findAllByPostIdAndCommentIdIsNullAndStatusAndCreatedAtLessThanEqual(UUID postId,
            DealReportStatus status, Instant until);
}
