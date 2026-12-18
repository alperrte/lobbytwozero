package com.ltz.game.infrastructure.persistence.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Game'in KENDİ kalıcı iş ilişkileri (GAME-26 yerel referans kontrolü). Durum/görünürlük filtresi yoktur: gizli, kaldırılmış ve
 * iptal edilmiş kayıtlar da sayılır. Katalog metadata'sı (medya, terimler, alan kilitleri), kimlik eşlemesi, operasyon/audit
 * kayıtları ve yeniden üretilebilir önbellekler kullanıcı iş ilişkisi değildir; sayılmaz.
 */
@Repository
public class GameIdentityLocalReferenceRepository {
    private static final String[] TABLES = {"game_developer_grants", "game_developer_contents", "game_developer_media",
        "game_update_notes", "game_developer_feedback"};
    private static final String COUNT_SQL = countSql();
    private static final List<String> DERIVED_CACHE_DELETES = List.of(
        "DELETE FROM game_achievement_definitions WHERE game_id IN (?, ?) AND provider IS NOT NULL",
        "DELETE FROM game_achievement_sync WHERE game_id IN (?, ?)",
        "DELETE FROM game_price_quotes WHERE game_id IN (?, ?)",
        "DELETE FROM game_price_refresh_state WHERE game_id IN (?, ?)",
        "DELETE FROM game_localized_descriptions WHERE game_id IN (?, ?)",
        "DELETE FROM game_rating_projection WHERE game_id IN (?, ?)");

    private final JdbcTemplate jdbc;

    public GameIdentityLocalReferenceRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static String countSql() {
        StringBuilder sql = new StringBuilder("SELECT ");
        for (int i = 0; i < TABLES.length; i++) {
            sql.append(i == 0 ? "" : " + ").append("(SELECT count(*) FROM ").append(TABLES[i]).append(" WHERE game_id = ?)");
        }
        return sql.append(" + (SELECT count(*) FROM game_achievement_definitions WHERE game_id = ? AND provider IS NULL)").toString();
    }

    /** Oyun başına toplam yerel ilişki sayısı. */
    public long count(UUID gameId) {
        Object[] arguments = new Object[TABLES.length + 1];
        java.util.Arrays.fill(arguments, gameId);
        Long total = jdbc.queryForObject(COUNT_SQL, Long.class, arguments);
        return total == null ? 0 : total;
    }

    /**
     * Commit sonrası türetilmiş verilerin atılması: fiyat teklifleri/yenileme durumu, yerelleştirilmiş açıklamalar ve Review puan
     * projeksiyonu dış kimlikten ya da Review verisinden üretilir; eşleme değiştiği için eski oyunda kalmaları yanlış anlam taşırdı
     * (projeksiyonda satır yoksa oyun puansızdır; taşıma yalnız Review'da sıfır ilişki varken yapılır). Sonraki turlar yeniden üretir.
     *
     * <p>DLC ana oyun bağlantıları da Steam/IGDB kimlik kanıtından türetilir: iki oyunun çocuk DLC'lerinin ve oyunların kendi
     * ana oyun bağlantısı sıfırlanır, "DLC_PARENT" gözlemi silinir; {@code DlcParentService} bağlantıyı yeni eşlemeye göre yeniden kurar.
     * Aksi halde eski ana oyuna bağlı DLC'ler kalıcı olarak yanlış oyunda görünürdü (yalnız bağlantısı boş DLC'ler aday olur).
     */
    public void invalidateDerivedCaches(UUID sourceGameId, UUID targetGameId) {
        for (String statement : DERIVED_CACHE_DELETES) {
            jdbc.update(statement, sourceGameId, targetGameId);
        }
        jdbc.update("DELETE FROM game_metadata_provenance WHERE field = 'DLC_PARENT' AND game_id IN"
                + " (SELECT id FROM games WHERE id IN (?, ?) OR parent_game_id IN (?, ?))",
                sourceGameId, targetGameId, sourceGameId, targetGameId);
        jdbc.update("UPDATE games SET parent_game_id = NULL, version = version + 1, updated_at = clock_timestamp()"
                + " WHERE parent_game_id IN (?, ?) OR (id IN (?, ?) AND parent_game_id IS NOT NULL)",
                sourceGameId, targetGameId, sourceGameId, targetGameId);
    }
}
