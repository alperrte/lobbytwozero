package com.ltz.auth.infrastructure.persistence.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.ltz.auth.domain.entity.MfaChallenge;

import jakarta.persistence.LockModeType;

/** Parola doğrulandıktan sonra ikinci faktörü bekleyen giriş adımları. */
public interface MfaChallengeRepository extends JpaRepository<MfaChallenge, UUID> {

    /** Challenge'ı kilitlemeden bulur. */
    @Query("select c from MfaChallenge c where c.challengeHash = :challengeHash")
    Optional<MfaChallenge> findByChallengeHash(String challengeHash);

    /** Challenge'ı kilitleyerek bulur. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from MfaChallenge c where c.challengeHash = :challengeHash")
    Optional<MfaChallenge> findByChallengeHashForUpdate(String challengeHash);
}
