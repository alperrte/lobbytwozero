package com.ltz.game.infrastructure.persistence;

import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** V171 verisi üzerinde V172 (LTZ puan projeksiyonu) yükseltmesi ve tablo kısıtları. */
class RatingProjectionMigrationTest {
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");
    JdbcTemplate jdbc;
    DriverManagerDataSource source;
    UUID game = UUID.randomUUID();

    @BeforeAll static void start() { POSTGRES.start(); }
    @AfterAll static void stop() { POSTGRES.stop(); }

    @BeforeEach void database() {
        String db = "rating_" + UUID.randomUUID().toString().replace("-", "");
        new JdbcTemplate(new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()))
                .execute("create database " + db);
        source = new DriverManagerDataSource("jdbc:postgresql://" + POSTGRES.getHost() + ":" + POSTGRES.getMappedPort(5432) + "/" + db,
                POSTGRES.getUsername(), POSTGRES.getPassword());
        Flyway.configure().dataSource(source).locations("classpath:db/migration").target("171").load().migrate();
        jdbc = new JdbcTemplate(source);
        jdbc.update("insert into games(id,title,normalized_title,created_at,updated_at) values (?,'Preserved','preserved',now(),now())", game);
        assertEquals(1, Flyway.configure().dataSource(source).locations("classpath:db/migration").target("172").load().migrate().migrationsExecuted);
    }

    @Test void upgradePreservesDataSeedsTheSingleStateRowAndValidates() {
        assertEquals("172", jdbc.queryForObject("select version from flyway_schema_history order by installed_rank desc limit 1", String.class));
        assertEquals(1, jdbc.queryForObject("select count(*) from games", Integer.class));
        assertEquals(1, jdbc.queryForObject("select count(*) from game_rating_sync_state", Integer.class));
        assertNull(jdbc.queryForObject("select last_completed_at from game_rating_sync_state", Object.class), "ilk tarama bitmeden hazır sayılmaz");
        assertEquals(0L, jdbc.queryForObject("select scan_generation from game_rating_sync_state", Long.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from game_rating_projection", Integer.class));
        Flyway.configure().dataSource(source).locations("classpath:db/migration").target("172").load().validate();
        assertEquals(0, Flyway.configure().dataSource(source).locations("classpath:db/migration").target("172").load().migrate().migrationsExecuted);
    }

    @Test void stateTableIsASingletonWithAConsistentLease() {
        var invalidValue1 = UUID.randomUUID();
        assertThrows(DataAccessException.class, () -> jdbc.update("insert into game_rating_sync_state(id) values (?)", invalidValue1));
        var invalidValue2 = UUID.randomUUID();
        assertThrows(DataAccessException.class, () -> jdbc.update("update game_rating_sync_state set lease_owner = ?", invalidValue2));
        assertThrows(DataAccessException.class, () -> jdbc.update("update game_rating_sync_state set lease_until = now()"));
        assertThrows(DataAccessException.class, () -> jdbc.update("update game_rating_sync_state set scan_generation = -1"));
    }

    @Test void halfStarAverageDownToHalfAPointIsAcceptedFromV179() {
        Flyway.configure().dataSource(source).locations("classpath:db/migration").target("179").load().migrate();
        UUID low = UUID.randomUUID();
        jdbc.update("insert into games(id,title,normalized_title,created_at,updated_at) values (?,'Low','low',now(),now())", low);
        jdbc.update("insert into game_rating_projection(game_id,average_rating,rating_count,last_seen_scan,synced_at) values (?,?,?,?,now())",
                low, new java.math.BigDecimal("0.50"), 1L, 1L);
        assertEquals(0, new java.math.BigDecimal("0.50").compareTo(jdbc.queryForObject(
                "select average_rating from game_rating_projection where game_id=?", java.math.BigDecimal.class, low)));
        var below = new java.math.BigDecimal("0.49");
        assertThrows(DataAccessException.class, () -> jdbc.update(
                "insert into game_rating_projection(game_id,average_rating,rating_count,last_seen_scan,synced_at) values (?,?,?,?,now())",
                game, below, 1L, 1L));
    }

    @Test void projectionRowsAreConsistentBoundedAndCascadeWithTheGame() {
        String insert = "insert into game_rating_projection(game_id,average_rating,rating_count,last_seen_scan,synced_at) values (?,?,?,?,now())";
        jdbc.update(insert, game, new java.math.BigDecimal("10.00"), 4L, 1L);
        var invalidValue3 = new java.math.BigDecimal("5.00");
        assertThrows(DataAccessException.class, () -> jdbc.update(insert, game, invalidValue3, 1L, 1L), "tekrarlı oyun");
        var invalidValue4 = new java.math.BigDecimal("5.00");
        var invalidValue5 = UUID.randomUUID();
        assertThrows(DataAccessException.class, () -> jdbc.update(insert, invalidValue5, invalidValue4, 1L, 1L), "olmayan oyun");
        UUID other = UUID.randomUUID();
        jdbc.update("insert into games(id,title,normalized_title,created_at,updated_at) values (?,'Other','other',now(),now())", other);
        var invalidValue6 = new java.math.BigDecimal("0.49");
        assertThrows(DataAccessException.class, () -> jdbc.update(insert, other, invalidValue6, 1L, 1L));
        var invalidValue7 = new java.math.BigDecimal("10.01");
        assertThrows(DataAccessException.class, () -> jdbc.update(insert, other, invalidValue7, 1L, 1L));
        var invalidValue8 = new java.math.BigDecimal("5.00");
        assertThrows(DataAccessException.class, () -> jdbc.update(insert, other, invalidValue8, 0L, 1L), "puanlı ama sayı 0");
        assertThrows(DataAccessException.class, () -> jdbc.update(insert, other, null, 2L, 1L), "sayı var ama ortalama yok");
        var invalidValue9 = new java.math.BigDecimal("5.00");
        assertThrows(DataAccessException.class, () -> jdbc.update(insert, other, invalidValue9, 1L, 0L), "tarama sayacı pozitif");
        jdbc.update(insert, other, null, 0L, 1L);
        assertNotNull(jdbc.queryForObject("select synced_at from game_rating_projection where game_id=?", Object.class, other));
        jdbc.update("delete from games where id=?", game);
        assertEquals(1, jdbc.queryForObject("select count(*) from game_rating_projection", Integer.class));
    }
}
