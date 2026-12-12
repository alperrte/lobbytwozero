package com.ltz.library.infrastructure.persistence.repository;

import com.ltz.library.application.port.GameIdentityReferences;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Library referansı: {@code library_entries} satırları (koleksiyon/favori/bitirildi; üçü de aynı satırdır). Satırın varlığı yeterlidir,
 * bayrak değerine bakılmaz. {@code game_snapshots} kullanıcı referansı değil, Game'den yeniden üretilebilir önbelleğidir; sayılmaz,
 * COMMITTED kararında silinir. {@code library_summary_outbox} oyun kimliği taşımaz.
 */
@Repository
public class LibraryGameIdentityReferences implements GameIdentityReferences {
    private final JdbcTemplate jdbc;

    public LibraryGameIdentityReferences(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public long count(UUID gameId) {
        Long count = jdbc.queryForObject("SELECT count(*) FROM library_entries WHERE game_id = ?", Long.class, gameId);
        return count == null ? 0 : count;
    }

    @Override
    public void invalidateDerivedData(UUID sourceGameId, UUID targetGameId) {
        jdbc.update("DELETE FROM game_snapshots WHERE game_id IN (?, ?)", sourceGameId, targetGameId);
    }
}
