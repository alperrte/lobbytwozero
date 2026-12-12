package com.ltz.performance.infrastructure.persistence.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * GAME-26 katılımcı kaydı. Yalnız protokol durumunu tutar; oyuna bağlı Performance kayıtlarına dokunmaz ve onları saymaz.
 * Aynı operasyonun eşzamanlı hazırlama/karar çağrıları transaction kapsamlı advisory kilitle sıraya girer.
 */
@Repository
public class GameIdentityOperationRepository {
    private static final String COLUMNS = "operation_id, kind, source_game_id, target_game_id, state, decision_version";
    private static final String FIND = "SELECT " + COLUMNS + " FROM game_identity_operations WHERE operation_id = ?";
    private static final String INSERT = "INSERT INTO game_identity_operations (operation_id, kind, source_game_id, target_game_id,"
            + " state, decision_version) VALUES (?, ?, ?, ?, ?, ?)";
    private static final String DECIDE = "UPDATE game_identity_operations SET state = ?, decision_version = ?,"
            + " updated_at = clock_timestamp(), version = version + 1 WHERE operation_id = ?";
    private static final String LOCK = "SELECT pg_advisory_xact_lock(hashtextextended(?, 0))::text";
    private static final String LIMIT = "SELECT set_config('lock_timeout', '2000ms', true)";

    private final JdbcTemplate jdbc;

    public GameIdentityOperationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Bu transaction'daki kilit beklemelerini sınırlar; HTTP açıkken süresiz kilit bekleyişi olmaz. */
    public void limitLockWait() {
        jdbc.queryForObject(LIMIT, String.class);
    }

    public void lockOperation(UUID operationId) {
        jdbc.queryForObject(LOCK, String.class, "ltz.game-identity.operation:" + operationId);
    }

    public Optional<Stored> find(UUID operationId) {
        return jdbc.query(FIND, (rs, _) -> map(rs), operationId).stream().findFirst();
    }

    public void insert(UUID operationId, Scope scope, String state, Integer decisionVersion) {
        jdbc.update(INSERT, operationId, scope.kind(), scope.sourceGameId(), scope.targetGameId(), state, decisionVersion);
    }

    public void decide(UUID operationId, String state, int decisionVersion) {
        jdbc.update(DECIDE, state, decisionVersion, operationId);
    }

    private static Stored map(ResultSet rs) throws SQLException {
        int version = rs.getInt("decision_version");
        Integer decisionVersion = rs.wasNull() ? null : version;
        return new Stored(rs.getObject("operation_id", UUID.class), rs.getString("kind"), rs.getObject("source_game_id", UUID.class),
                rs.getObject("target_game_id", UUID.class), rs.getString("state"), decisionVersion);
    }

    public record Scope(String kind, UUID sourceGameId, UUID targetGameId) { }

    public record Stored(UUID operationId, String kind, UUID sourceGameId, UUID targetGameId, String state, Integer decisionVersion) { }
}
