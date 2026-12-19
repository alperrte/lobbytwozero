package com.ltz.performance.infrastructure.persistence.repository;

import com.ltz.performance.domain.entity.PerformanceExperience;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Topluluk deneyimleri için JPA deposu; sahiplik sorgu içinde zorlanır.
 */
public interface PerformanceExperienceRepository extends JpaRepository<PerformanceExperience, UUID> {
    /** Sahiplik sorguya gömülüdür: yabancı kayıt ile olmayan kayıt aynı şekilde "yok" döner (IDOR). */
    Optional<PerformanceExperience> findByIdAndUserId(UUID id, UUID userId);

    Optional<PerformanceExperience> findByUserIdAndClientRequestId(UUID userId, UUID clientRequestId);

    long countByUserId(UUID userId);

    List<PerformanceExperience> findByUserIdOrderByCreatedAtDescIdDesc(UUID userId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from PerformanceExperience e where e.id = :id and e.userId = :userId")
    int deleteOwned(@Param("id") UUID id, @Param("userId") UUID userId);
}
