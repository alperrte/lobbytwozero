package com.ltz.review.infrastructure.persistence.repository;

import com.ltz.review.api.dto.response.PersonalRatingsResponse.Item;
import com.ltz.review.api.dto.response.RatingResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class RatingRepository {
    private static final String RATING = "rating";
    // İlk sayfada alınan zaman sınırı sonradan eklenen puanları dışarıda tutar.
    // Mevcut puanlar güncellenir veya silinirse değişiklik sonraki okumaya yansır.
    private static final String PAGE_SELECT = """
            SELECT game_id, rating, ceil(rating)::int AS bucket, updated_at FROM game_ratings
            WHERE user_id = :owner AND created_at < :before""";
    private static final String PAGE_FIRST = PAGE_SELECT + " ORDER BY game_id LIMIT :limit";
    private static final String PAGE_AFTER = PAGE_SELECT + " AND game_id > :after ORDER BY game_id LIMIT :limit";

    private final JdbcClient jdbc;

    public RatingRepository(JdbcClient jdbc) { this.jdbc = jdbc; }

    public void put(UUID userId, UUID gameId, BigDecimal rating) {
        jdbc.sql("""
                INSERT INTO game_ratings (id, user_id, game_id, rating, created_at, updated_at)
                VALUES (:id, :user, :game, :rating, clock_timestamp(), clock_timestamp())
                ON CONFLICT (user_id, game_id) DO UPDATE
                SET rating = EXCLUDED.rating, version = game_ratings.version + 1, updated_at = clock_timestamp()
                WHERE game_ratings.rating <> EXCLUDED.rating
                """).param("id", UUID.randomUUID()).param("user", userId).param("game", gameId).param(RATING, rating).update();
    }

    public Optional<RatingResponse> find(UUID userId, UUID gameId) {
        return jdbc.sql("SELECT game_id, rating, version, created_at, updated_at FROM game_ratings WHERE user_id = :user AND game_id = :game")
                .param("user", userId).param("game", gameId)
                .query((rs, _) -> new RatingResponse(rs.getObject("game_id", UUID.class), rs.getBigDecimal(RATING), rs.getLong("version"),
                        rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("updated_at").toInstant())).optional();
    }

    public Instant readTime() {
        return Objects.requireNonNull(jdbc.sql("SELECT clock_timestamp()").query(OffsetDateTime.class).single(),
                "Database clock returned no value").toInstant();
    }

    public List<Item> findPage(UUID owner, UUID after, Instant before, int limit) {
        var query = jdbc.sql(after == null ? PAGE_FIRST : PAGE_AFTER)
                .param("owner", owner).param("before", before.atOffset(ZoneOffset.UTC)).param("limit", limit);
        if (after != null) query.param("after", after);
        return query.query((rs, _) -> new Item(rs.getObject("game_id", UUID.class), rs.getInt("bucket"), rs.getBigDecimal(RATING),
                rs.getTimestamp("updated_at").toInstant())).list();
    }
}
