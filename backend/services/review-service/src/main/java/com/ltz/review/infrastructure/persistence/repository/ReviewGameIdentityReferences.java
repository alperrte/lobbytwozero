package com.ltz.review.infrastructure.persistence.repository;

import com.ltz.review.application.port.GameIdentityReferences;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Review referansı: {@code game_ratings}, {@code reviews} ve {@code game_recommendations} satırları. Görünürlük/durum filtresi yoktur:
 * HIDDEN, ARCHIVED ve soft-delete (DELETED) incelemeler ile gizlenmiş kayıtlar da sayılır. Review'da yeniden üretilebilir oyun
 * önbelleği yoktur (puan özetleri her okumada {@code game_ratings}'ten hesaplanır); bu yüzden commit sonrası temizlenecek veri yoktur.
 * Rapor, beğeni ve moderasyon kayıtları oyun kimliği taşımaz; inceleme kimliğine bağlıdır.
 */
@Repository
public class ReviewGameIdentityReferences implements GameIdentityReferences {
    private final JdbcTemplate jdbc;

    public ReviewGameIdentityReferences(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public long count(UUID gameId) {
        Long count = jdbc.queryForObject("SELECT (SELECT count(*) FROM game_ratings WHERE game_id = ?)"
                + " + (SELECT count(*) FROM reviews WHERE game_id = ?)"
                + " + (SELECT count(*) FROM game_recommendations WHERE game_id = ?)", Long.class, gameId, gameId, gameId);
        return count == null ? 0 : count;
    }

    @Override
    public void invalidateDerivedData(UUID sourceGameId, UUID targetGameId) {
        // Türetilmiş kalıcı önbellek yok.
    }
}
