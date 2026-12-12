package com.ltz.lfp.infrastructure.persistence.repository;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.ltz.lfp.application.port.GameIdentityReferences;

/**
 * LFP referansı: {@code lfp_listings.game_id}. İlanın durumu (açık, kapalı, süresi dolmuş) sayıma etki etmez: oyuna bağlı her kalıcı
 * ilan kullanıcı verisidir ve otomatik taşınmaz; {@code game_title_snapshot} değiştirilmez. Yeniden üretilebilir oyun önbelleği
 * tutulmaz; COMMITTED kararında silinecek bir şey bulunmaz.
 */
@Repository
public class LfpGameIdentityReferences implements GameIdentityReferences {

    private final JdbcTemplate jdbc;

    public LfpGameIdentityReferences(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public long count(UUID gameId) {
        Long count = jdbc.queryForObject("SELECT count(*) FROM lfp_listings WHERE game_id = ?", Long.class, gameId);
        return count == null ? 0 : count;
    }

    @Override
    public void invalidateDerivedData(UUID sourceGameId, UUID targetGameId) {
        // LFP yeniden üretilebilir oyun önbelleği tutmaz.
    }
}
