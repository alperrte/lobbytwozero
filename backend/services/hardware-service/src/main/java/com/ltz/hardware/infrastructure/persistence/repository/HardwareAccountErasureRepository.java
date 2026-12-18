package com.ltz.hardware.infrastructure.persistence.repository;

import com.ltz.hardware.application.port.HardwareAccountErasure;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Auth'un hesap silme çağrısını uygular: hesap kilidini alır, 17 dakikalık bir silme çiti yazar
 * (çit süresi kısalmaz) ve {@code erase_hardware_account} SQL fonksiyonuyla hesabın verilerini
 * siler. Çit, silme sürerken eski jetonlarla yeni yazma yapılmasını engeller.
 */
@Repository
public class HardwareAccountErasureRepository implements HardwareAccountErasure {
    private final JdbcTemplate jdbc;
    private final HardwareAccountAccessGuard guard;
    public HardwareAccountErasureRepository(JdbcTemplate jdbc, HardwareAccountAccessGuard guard) {
        this.jdbc = jdbc;
        this.guard = guard;
    }

    /**
     * Hesabı siler; silme gerçekleştiyse true döner. İşlem içinde çağrılmalıdır: {@code set_config}
     * üçüncü parametresi true olduğundan zaman aşımları yalnız bu işlem için geçerlidir.
     */
    @Override public boolean erase(UUID accountId) {
        // Kilit ve sorgu beklemeleri Auth'un 5 saniyelik HTTP zaman aşımının altında tutulur.
        jdbc.queryForList("SELECT set_config('lock_timeout','2000ms',true)");
        jdbc.queryForList("SELECT set_config('statement_timeout','3000ms',true)");
        guard.lock(accountId);
        jdbc.update("""
            INSERT INTO hardware_account_erasure_fences(account_hash,expires_at)
            VALUES (?,clock_timestamp()+interval '17 minutes') ON CONFLICT(account_hash)
            DO UPDATE SET expires_at=GREATEST(hardware_account_erasure_fences.expires_at,EXCLUDED.expires_at)
            """, HardwareAccountAccessGuard.accountHash(accountId));
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT erase_hardware_account(?)", Boolean.class, accountId));
    }
}
