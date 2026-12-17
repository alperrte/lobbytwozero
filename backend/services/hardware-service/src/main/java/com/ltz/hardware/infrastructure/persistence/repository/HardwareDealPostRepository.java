package com.ltz.hardware.infrastructure.persistence.repository;

import com.ltz.hardware.domain.entity.HardwareDealPost;
import com.ltz.hardware.domain.enums.DealContentStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/**
  * Fırsat gönderileri. {@code findOwnedForUpdate} yalnız yazarın silinmemiş gönderisini yazma
  * kilidiyle getirir.
 */
public interface HardwareDealPostRepository
        extends JpaRepository<HardwareDealPost, UUID>, JpaSpecificationExecutor<HardwareDealPost> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from HardwareDealPost p where p.id = :id and p.authorId = :authorId and p.status <> 'DELETED'")
    Optional<HardwareDealPost> findOwnedForUpdate(UUID id, UUID authorId);

    Optional<HardwareDealPost> findByIdAndStatusNot(UUID id, DealContentStatus status);

    long countByAuthorIdAndCreatedAtAfter(UUID authorId, Instant after);

    /** Yazarın silinmemiş gönderileri arasında aynı başlık (büyük/küçük harf duyarsız) var mı. */
    @Query("select count(p) > 0 from HardwareDealPost p where p.authorId = :authorId and p.status <> 'DELETED' "
            + "and lower(p.title) = lower(:title)")
    boolean existsActiveTitle(UUID authorId, String title);
}
