package com.ltz.auth.infrastructure.persistence.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.ltz.auth.domain.entity.RecoveryCode;

import jakarta.persistence.LockModeType;

/** 2FA kurtarma kodları (hash olarak); her kod bir kez kullanılır. */
public interface RecoveryCodeRepository extends JpaRepository<RecoveryCode, UUID> {

    /** Kullanılmamış kurtarma kodunu kilitleyerek bulur. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select c from RecoveryCode c
            where c.accountId = :accountId and c.codeHash = :codeHash and c.usedAt is null
            """)
    Optional<RecoveryCode> findUnusedForUpdate(UUID accountId, String codeHash);

    /** Hesabın tüm kurtarma kodlarını siler. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from RecoveryCode c where c.accountId = :accountId")
    int deleteAllByAccountId(UUID accountId);
}
