package com.ltz.performance.infrastructure.persistence.repository;

import com.ltz.performance.domain.entity.SyncConsent;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Senkronizasyon izni için JPA deposu; anahtar kullanıcı kimliğidir (kullanıcı başına tek kayıt).
 */
public interface SyncConsentRepository extends JpaRepository<SyncConsent, UUID> { }
