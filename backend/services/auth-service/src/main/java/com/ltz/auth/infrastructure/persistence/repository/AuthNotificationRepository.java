package com.ltz.auth.infrastructure.persistence.repository;

import com.ltz.auth.domain.entity.AuthNotification;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;

/** Gönderilmeyi bekleyen güvenlik bildirimi e-postaları (outbox). */
public interface AuthNotificationRepository extends JpaRepository<AuthNotification, UUID> {

    /** Vadesi gelen bildirimleri kilitler; başkasının kilitlediklerini atlar. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
    @Query("select n from AuthNotification n where n.nextAttemptAt <= :now order by n.nextAttemptAt")
    List<AuthNotification> findDue(Instant now, Pageable page);

    /** Vadesi geldiyse tek bildirimi kilitler. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
    @Query("select n from AuthNotification n where n.id = :id and n.nextAttemptAt <= :now")
    Optional<AuthNotification> findDueById(UUID id, Instant now);

    /** Bildirimi kimliğiyle kilitleyerek bulur. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from AuthNotification n where n.id = :id")
    Optional<AuthNotification> findByIdForUpdate(UUID id);

    /** Eşikten eski bildirimleri siler. */
    @Modifying(flushAutomatically = true)
    @Query("delete from AuthNotification n where n.createdAt < :cutoff")
    int deleteCreatedBefore(Instant cutoff);
}
