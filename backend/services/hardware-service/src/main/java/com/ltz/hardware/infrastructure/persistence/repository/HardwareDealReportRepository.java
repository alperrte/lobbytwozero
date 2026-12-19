package com.ltz.hardware.infrastructure.persistence.repository;

import com.ltz.hardware.domain.entity.HardwareDealReport;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Fırsat şikayetleri; aynı kullanıcı aynı gönderi veya yorumu bir kez şikayet edebilir. */
public interface HardwareDealReportRepository extends JpaRepository<HardwareDealReport, UUID> {
    boolean existsByPostIdAndReporterIdAndCommentIdIsNull(UUID postId, UUID reporterId);

    boolean existsByCommentIdAndReporterId(UUID commentId, UUID reporterId);
}
