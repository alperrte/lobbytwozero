package com.ltz.auth.infrastructure.persistence.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.ltz.auth.domain.entity.GoogleRegistration;

import jakarta.persistence.LockModeType;

/** Google ile girişte, kullanıcı adı seçilene kadar bekleyen kayıtlar. */
public interface GoogleRegistrationRepository extends JpaRepository<GoogleRegistration, String> {

    /** Bekleyen kaydı token hash'iyle kilitleyerek bulur. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from GoogleRegistration r where r.tokenHash = :tokenHash")
    Optional<GoogleRegistration> findByTokenHashForUpdate(String tokenHash);
}
