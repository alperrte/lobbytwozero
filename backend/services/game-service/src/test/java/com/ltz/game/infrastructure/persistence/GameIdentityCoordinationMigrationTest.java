package com.ltz.game.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** V177 (GAME-26 koordinasyon kaydı): dolu V176 veritabanını kayıpsız yükseltir; tablolar yalnız yeni yapıdır ve kısıtlarını uygular. */
class GameIdentityCoordinationMigrationTest {
    private static final String INSERT = "insert into game_identity_operations(operation_id,idempotency_key,request_fingerprint,kind,provider,"
            + "external_id,source_game_id,target_game_id,actor_id,evidence,state) values (?,?,?,?,'STEAM',?,?,?,?,'Doğrulanmış kanıt',?)";

    @Test void populatedV176UpgradesWithoutTouchingDataAndTheTablesEnforceTheirRules() {
        try (var pg = new PostgreSQLContainer("postgres:17-alpine")) {
            pg.start();
            var ds = new DriverManagerDataSource(pg.getJdbcUrl(), pg.getUsername(), pg.getPassword());
            Flyway.configure().dataSource(ds).locations("classpath:db/migration").target("176").load().migrate();
            var jdbc = new JdbcTemplate(ds);
            jdbc.update("insert into games(id,title,normalized_title,origin,game_type,created_at,updated_at) values (?,'Existing','existing','EXTERNAL','MAIN_GAME',now(),now())",
                    UUID.randomUUID());
            String rows = "select to_jsonb(t)::text from games t";
            var before = jdbc.queryForList(rows, String.class);
            assertNull(jdbc.queryForList("select to_regclass('public.game_identity_operations')::text", String.class).getFirst());

            assertEquals(1, Flyway.configure().dataSource(ds).locations("classpath:db/migration").target("177").load().migrate().migrationsExecuted, "yalnız V177");
            assertEquals(before, jdbc.queryForList(rows, String.class), "mevcut oyun satırları değişmez");

            UUID source = UUID.randomUUID();
            UUID target = UUID.randomUUID();
            UUID operation = UUID.randomUUID();
            insert(jdbc, operation, "key-0001", "REASSIGN", "100", source, target, "PREPARING");
            UUID attempt = UUID.randomUUID();
            assertThrows(DataAccessException.class, () -> insert(jdbc, attempt, "key-0001", "REASSIGN", "101", source, target,
                    "PREPARING"), "idempotency anahtarı tekildir");
            assertThrows(DataAccessException.class, () -> insert(jdbc, attempt, "key-0002", "REASSIGN", "100", source, target,
                    "PREPARING"), "aynı dış kimlik için tek açık operasyon");
            assertThrows(DataAccessException.class, () -> insert(jdbc, attempt, "key-0003", "MERGE", "102", source, target,
                    "PREPARING"), "tür REASSIGN/SPLIT olmalı");
            assertThrows(DataAccessException.class, () -> insert(jdbc, attempt, "key-0004", "SPLIT", "103", source, source,
                    "PREPARING"), "kaynak ve hedef farklı olmalı");
            assertThrows(DataAccessException.class, () -> insert(jdbc, attempt, "key-0005", "SPLIT", "104", source, target,
                    "COMMITTED"), "karar sürümü olmadan terminal durum olmaz");
            assertThrows(DataAccessException.class, () -> jdbc.update("update game_identity_operations set state='ABORTED', decision_version=1,"
                    + " decided_at=now() where operation_id=?", operation), "iptal nedeni zorunlu");
            jdbc.update("update game_identity_operations set state='ABORTED', abort_reason='X', decision_version=1, decided_at=now()"
                    + " where operation_id=?", operation);
            insert(jdbc, UUID.randomUUID(), "key-0006", "REASSIGN", "100", source, target, "PREPARING"); // önceki terminal oldu

            jdbc.update("insert into game_identity_operation_participants(operation_id,participant) values (?,'library-service')", operation);
            UUID orphan = UUID.randomUUID();
            assertThrows(DataAccessException.class, () -> jdbc.update(
                    "insert into game_identity_operation_participants(operation_id,participant) values (?,'library-service')", operation));
            assertThrows(DataAccessException.class, () -> jdbc.update(
                    "insert into game_identity_operation_participants(operation_id,participant) values (?,'Bad Name')", operation));
            assertThrows(DataAccessException.class, () -> jdbc.update(
                    "insert into game_identity_operation_participants(operation_id,participant) values (?,'x-service')", orphan),
                    "operasyonsuz katılımcı olmaz");
            assertThrows(DataAccessException.class, () -> jdbc.update("delete from game_identity_operations where operation_id=?", operation),
                    "katılımcı kaydı olan operasyon silinemez");
            assertEquals(0, Flyway.configure().dataSource(ds).locations("classpath:db/migration").target("177").load().migrate().migrationsExecuted, "ikinci çalıştırma işlem yapmaz");
        }
    }

    private static void insert(JdbcTemplate jdbc, UUID id, String key, String kind, String external, UUID source, UUID target, String state) {
        jdbc.update(INSERT, id, key, "0".repeat(64), kind, external, source, target, UUID.randomUUID(), state);
    }
}
