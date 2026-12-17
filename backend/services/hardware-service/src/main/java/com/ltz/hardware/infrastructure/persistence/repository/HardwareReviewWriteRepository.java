package com.ltz.hardware.infrastructure.persistence.repository;

import com.ltz.hardware.domain.entity.CatalogText;
import com.ltz.hardware.domain.entity.HardwareReviewText;
import com.ltz.hardware.domain.exception.HardwareRateLimitException;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
  * Yorum yazma işlemleri için hız sınırı ve denetim kaydı. Sınır, {@code hardware_write_limits}
  * tablosunda dakika
 * penceresi başına sayaçla uygulanır: aktör 20/dk (moderatör 60/dk), bağlantı ucu (peer) 120/dk.
 */
@Repository
public class HardwareReviewWriteRepository {
    private static final int ACTOR_PER_MINUTE = 20;
    private static final int MODERATOR_PER_MINUTE = 60;
    private static final int PEER_PER_MINUTE = 120;
    private static final int MAX_PEER_LENGTH = 128;

    private final JdbcTemplate jdbc;
    public HardwareReviewWriteRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public void limit(UUID actorId, String peer, boolean moderator) {
        if (peer == null || peer.isBlank() || peer.length() > MAX_PEER_LENGTH) throw new IllegalArgumentException("Geçersiz bağlantı bağlamı");
        acquire((moderator ? "moderator:" : "actor:") + actorId, moderator ? MODERATOR_PER_MINUTE : ACTOR_PER_MINUTE);
        acquire("peer:" + HardwareReviewText.hash(peer), PEER_PER_MINUTE);
    }

    /**
      * Sayacı atomik artırır; INSERT ... ON CONFLICT ... WHERE hits &lt; limit satır döndürmezse
      * limit
     * dolmuştur ve {@code HardwareRateLimitException} fırlatılır.
     */
    private void acquire(String key, int limit) {
        var updated = jdbc.queryForList("""
            INSERT INTO hardware_write_limits(bucket_key,window_start,hits)
            VALUES (?,date_trunc('minute',now()),1)
            ON CONFLICT (bucket_key,window_start) DO UPDATE SET hits=hardware_write_limits.hits+1
            WHERE hardware_write_limits.hits < ? RETURNING hits
            """, Integer.class, key, limit);
        if (updated.isEmpty()) throw new HardwareRateLimitException();
    }

    public void append(UUID actorId, String action, UUID targetId, String reason) {
        jdbc.update("INSERT INTO hardware_review_audit(id,actor_id,action,target_id,reason) VALUES (?,?,?,?,?)",
                UUID.randomUUID(), actorId, action, targetId, CatalogText.clean(reason, 500));
    }

    @Scheduled(initialDelay = 60000, fixedDelay = 60000)
    @Transactional
    /** 2 dakikadan eski sayaç pencerelerini siler. */
    public void clearExpiredLimits() {
        jdbc.update("DELETE FROM hardware_write_limits WHERE window_start < now() - interval '2 minutes'");
    }
}
