package com.ltz.hardware.infrastructure.persistence.repository;

import com.ltz.hardware.domain.exception.HardwareSyncCapacityException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Senkronizasyon uygulama için idempotency makbuzları. Makbuz 24 saat geçerlidir ve istek özetiyle
 * birlikte saklanır; profil başına en çok 500 makbuz tutulur.
 */
@Repository
public class HardwareSyncReceiptRepository {
    /** Profil başına saklanabilecek en çok makbuz. */
    static final int MAX_RECEIPTS = 500;
    /** Makbuzun idempotency için geçerli kaldığı süre. */
    private static final Duration RECEIPT_TTL = Duration.ofHours(24);
    /** Süresi dolan makbuzların temizlik aralığı (ilk çalışma gecikmesiyle aynı), milisaniye. */
    private static final long RECEIPT_SWEEP_INTERVAL_MS = 60L * 60 * 1000;

    private final JdbcTemplate jdbc;
    public HardwareSyncReceiptRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public record Cached(String requestHash, String responseBody) { }

    /** Süresi dolmamış makbuz varsa istek özeti ve ilk yanıt gövdesiyle döner (tekrar isteğe aynı yanıt). */
    public Optional<Cached> findLive(UUID profileId, UUID key, Instant now) {
        return jdbc.query("""
                SELECT request_hash,response_body::text FROM hardware_sync_receipts
                WHERE profile_id=? AND idempotency_key=? AND expires_at>?
                """, (row, _) -> new Cached(row.getString(1), row.getString(2)), profileId, key, Timestamp.from(now))
                .stream().findFirst();
    }

    /**
     * Önce süresi dolanları siler, kapasiteyi (500) denetler, sonra makbuzu yazar. Üst profil
     * kilidi kapasite, benzersiz anahtarlar ve iş değişikliklerini sıraya alır; bu yüzden ayrı bir
     * kilit gerekmez. Kapasite doluysa {@code HardwareSyncCapacityException} fırlatılır.
     */
    public void store(UUID profileId, UUID key, UUID generation, long sequence,
            String hash, String responseBody, Instant now) {
        jdbc.update("DELETE FROM hardware_sync_receipts WHERE profile_id=? AND expires_at<=?", profileId, Timestamp.from(now));
        Long count = jdbc.queryForObject("SELECT count(*) FROM hardware_sync_receipts WHERE profile_id=?", Long.class, profileId);
        if (count != null && count >= MAX_RECEIPTS) throw new HardwareSyncCapacityException();
        jdbc.update("""
            INSERT INTO hardware_sync_receipts(id,profile_id,idempotency_key,generation,sequence,request_hash,response_body,created_at,expires_at)
            VALUES (?,?,?,?,?,?,CAST(? AS jsonb),?,?)
            """, UUID.randomUUID(), profileId, key, generation, sequence, hash, responseBody,
                Timestamp.from(now), Timestamp.from(now.plus(RECEIPT_TTL)));
    }

    /** Süresi dolan makbuzları saatte bir temizler (profil başına sayım kapasiteyi aşmasın). */
    @Scheduled(initialDelay = RECEIPT_SWEEP_INTERVAL_MS, fixedDelay = RECEIPT_SWEEP_INTERVAL_MS)
    @Transactional
    public void clearExpired() { jdbc.update("DELETE FROM hardware_sync_receipts WHERE expires_at<=now()"); }
}
