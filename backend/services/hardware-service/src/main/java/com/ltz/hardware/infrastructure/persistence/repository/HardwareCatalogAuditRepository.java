package com.ltz.hardware.infrastructure.persistence.repository;

import com.ltz.hardware.domain.entity.CatalogText;
import com.ltz.hardware.domain.exception.HardwareRateLimitException;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Katalog yönetim işlemlerinin denetim kaydı (append-only; güncelleme/silme API'si bilinçli olarak
 * yoktur). Değişikliği yapan işlemin içinde çağrılmalıdır. Aktör başına dakikada en çok
 * {@value #MAX_WRITES_PER_MINUTE} kayıt yazılabilir.
 */
@Repository
public class HardwareCatalogAuditRepository {
    private static final int MAX_WRITES_PER_MINUTE = 60;
    /** Denetim gerekçesi üst sınırı; reason varchar(500) kolonu ve CHECK kısıtıyla aynıdır. */
    private static final int MAX_REASON_LENGTH = 500;

    private final JdbcTemplate jdbc;

    public HardwareCatalogAuditRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /**
     * Denetim kaydı ekler; sebep temizlenip MAX_REASON_LENGTH karaktere kısaltılır. İşlem kapsamlı danışma kilidi
     * (tohum 0) aktörün eşzamanlı yazmalarını sıraya sokar, böylece dakikalık sayım yarışta aşılamaz;
     * bu yüzden açık bir işlem gerekir. Sınır aşılırsa {@code HardwareRateLimitException} fırlatılır.
     */
    public void append(UUID actorId, String action, UUID targetId, String reason) {
        String safeReason = CatalogText.clean(reason, MAX_REASON_LENGTH);
        // Yalnız bu aktörün yazmaları, servis örnekleri arasında sıraya alınır.
        jdbc.queryForList("SELECT pg_advisory_xact_lock(hashtextextended(CAST(? AS text), 0))", actorId.toString());
        Long recent = jdbc.queryForObject("""
                SELECT count(*) FROM hardware_catalog_audit
                WHERE actor_id = ? AND created_at > now() - interval '1 minute'
                """, Long.class, actorId);
        if (recent != null && recent >= MAX_WRITES_PER_MINUTE) throw new HardwareRateLimitException();
        jdbc.update("INSERT INTO hardware_catalog_audit(id,actor_id,action,target_id,reason) VALUES (?,?,?,?,?)",
                UUID.randomUUID(), actorId, action, targetId, safeReason);
    }
}
