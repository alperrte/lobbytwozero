package com.ltz.hardware.infrastructure.persistence.repository;

import com.ltz.hardware.domain.entity.HardwareReviewReport;
import com.ltz.hardware.domain.enums.HardwareReviewReportStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Yorum şikayetleri; bir kullanıcı bir yorumu bir kez şikayet edebilir. */
public interface HardwareReviewReportRepository extends JpaRepository<HardwareReviewReport, UUID> {
    boolean existsByReviewIdAndReporterId(UUID reviewId, UUID reporterId);
    Optional<HardwareReviewReport> findByIdAndReporterId(UUID id, UUID reporterId);
    Page<HardwareReviewReport> findAllByReviewId(UUID reviewId, Pageable pageable);
    List<HardwareReviewReport> findAllByReviewIdAndStatus(UUID reviewId, HardwareReviewReportStatus status);
    /** Karar anından sonra gelen raporlar dışarıda kalır. */
    List<HardwareReviewReport> findAllByReviewIdAndStatusAndCreatedAtLessThanEqual(UUID reviewId,
            HardwareReviewReportStatus status, Instant until);
}
