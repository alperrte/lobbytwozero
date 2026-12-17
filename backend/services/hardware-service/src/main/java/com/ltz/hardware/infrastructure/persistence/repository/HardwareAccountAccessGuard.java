package com.ltz.hardware.infrastructure.persistence.repository;

import com.ltz.hardware.domain.entity.HardwareSyncDigest;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
  * Hesap silme (erasure) ile eşzamanlı yazmaları sıralayan koruma. Hesap başına {@code
  * pg_advisory_xact_lock}
  * (anahtar sınıfı 41) işlem sonuna kadar tutulur; silme çiti varsa erişim {@code
  * CredentialsExpiredException} ile reddedilir.
 */
@Repository
public class HardwareAccountAccessGuard {
    private final JdbcTemplate jdbc;
    public HardwareAccountAccessGuard(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /** Veritabanına ham hesap kimliği yerine özet yazılır. */
    public static String accountHash(UUID accountId) { return HardwareSyncDigest.hash(accountId.toString()); }

    /** Hesap kilidini alır; yalnız aktif bir işlem içinde çağrılabilir. */
    public void lock(UUID accountId) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("Hesap kilidi işlem (transaction) gerektirir");
        }
        jdbc.queryForList("SELECT pg_advisory_xact_lock(hashtextextended(?, 41))", accountHash(accountId));
    }

    /**
      * Yazma işleminde önce hesap kilidini alır, sonra süresi dolmamış bir silme çiti varsa erişimi
      * reddeder.
     */
    public void requireActive(UUID accountId) {
        if (TransactionSynchronizationManager.isActualTransactionActive()
                && !TransactionSynchronizationManager.isCurrentTransactionReadOnly()) lock(accountId);
        Boolean erased = jdbc.queryForObject("""
            SELECT EXISTS(SELECT 1 FROM hardware_account_erasure_fences
            WHERE account_hash=? AND expires_at > clock_timestamp())
            """, Boolean.class, accountHash(accountId));
        if (Boolean.TRUE.equals(erased)) throw new CredentialsExpiredException("Hesap erişimi sona erdi");
    }

    @Scheduled(initialDelay = 60000, fixedDelay = 60000)
    @Transactional
    /** Süresi dolan silme çitlerini dakikada bir temizler. */
    public void clearExpiredFences() {
        jdbc.update("DELETE FROM hardware_account_erasure_fences WHERE expires_at <= clock_timestamp()");
    }
}
