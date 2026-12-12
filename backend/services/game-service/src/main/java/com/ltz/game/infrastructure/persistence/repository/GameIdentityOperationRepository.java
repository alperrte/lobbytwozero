package com.ltz.game.infrastructure.persistence.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * GAME-26 koordinatör kaydı. Kalıcı oyun kilidi, transaction kapsamlı PostgreSQL advisory kilididir (katılımcı servislerle aynı
 * anahtar biçimi): koordinatör özel (exclusive), yeni referans yazan yerel yollar paylaşımlı (shared) alır. İlişki henüz yokken de
 * kilitlenebildiği için "sayım sonrası yeni yazım" yarışı oluşamaz. Kilitler çağıranın transaction'ı bitince kendiliğinden kalkar.
 * Karar geçişleri tek yönlü ve koşulludur (yalnız PREPARING → COMMITTED/ABORTED), bu yüzden ilk karar sessizce değişmez.
 */
@Repository
public class GameIdentityOperationRepository {
    private static final String LOCK_NOT_AVAILABLE = "55P03";
    private static final String LOCK_EXCLUSIVE = "SELECT pg_advisory_xact_lock(hashtextextended(?, 0))::text";
    private static final String LOCK_SHARED = "SELECT pg_advisory_xact_lock_shared(hashtextextended(?, 0))::text";
    private static final String COLUMNS = "operation_id, idempotency_key, request_fingerprint, kind, provider, external_id,"
            + " source_game_id, target_game_id, actor_id, evidence, state, abort_reason, decision_version, fence, created_at, updated_at";
    private static final String SELECT_OPERATION = "SELECT " + COLUMNS + " FROM game_identity_operations";
    private static final String PARTICIPANT_COLUMNS = "operation_id, participant, prepare_state, prepare_error, finalize_state,"
            + " finalize_attempts, next_attempt_at, last_error,"
            + " (next_attempt_at IS NULL OR next_attempt_at <= clock_timestamp()) AS due";

    private final JdbcTemplate jdbc;

    public GameIdentityOperationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Operasyon satırı. */
    public record Operation(UUID operationId, String idempotencyKey, String fingerprint, String kind, String provider,
            String externalId, UUID sourceGameId, UUID targetGameId, UUID actorId, String evidence, String state,
            String abortReason, Integer decisionVersion, long fence, Instant createdAt, Instant updatedAt) {
        public boolean preparing() {
            return "PREPARING".equals(state);
        }
    }

    /** Katılımcı satırı. */
    public record Participant(UUID operationId, String participant, String prepareState, String prepareError,
            String finalizeState, int finalizeAttempts, Instant nextAttemptAt, String lastError, boolean due) { }

    /** Bu transaction'daki kilit beklemelerini sınırlar; HTTP açıkken süresiz kilit bekleyişi olmaz. */
    public void limitLockWait() {
        jdbc.queryForObject("SELECT set_config('lock_timeout', '2000ms', true)", String.class);
    }

    /**
     * Yalnız oyunun paylaşımlı advisory kilidi için 2 sn sınır koyar ve alındıktan sonra önceki {@code lock_timeout} değerini geri
     * yükler. Yazıcı transaction'ının sonraki satır kilitleri ({@code games.lockGame}) eskisi gibi bekler; sınır onlara sızmaz.
     */
    public void lockGameSharedBounded(UUID gameId) {
        String previous = jdbc.queryForObject("SELECT current_setting('lock_timeout')", String.class);
        limitLockWait();
        lockGameShared(gameId);
        jdbc.queryForObject("SELECT set_config('lock_timeout', ?, true)", String.class, previous);
    }

    public void lockGameExclusive(UUID gameId) {
        advisoryLock(LOCK_EXCLUSIVE, gameKey(gameId));
    }

    public void lockGameShared(UUID gameId) {
        advisoryLock(LOCK_SHARED, gameKey(gameId));
    }

    /** Aynı idempotency anahtarıyla gelen eşzamanlı isteklerin tekilleştirilmesi için transaction kapsamlı kilit. */
    public void lockKey(String idempotencyKey) {
        advisoryLock(LOCK_EXCLUSIVE, "ltz.game-identity.key:" + idempotencyKey);
    }

    /**
     * Tüm advisory kilitler tek yerden alınır. Spring JDBC, PostgreSQL 55P03'ü (lock_not_available, {@code lock_timeout} aşımı)
     * sınıflandırmaz ve {@link UncategorizedSQLException} fırlatır; çağıranların (koordinatör 503, yerel guard 503) yakalayabilmesi
     * için burada {@link CannotAcquireLockException}'a çevrilir.
     */
    private void advisoryLock(String sql, String key) {
        try {
            jdbc.queryForObject(sql, String.class, key);
        } catch (UncategorizedSQLException error) {
            SQLException cause = error.getSQLException();
            if (cause != null && LOCK_NOT_AVAILABLE.equals(cause.getSQLState())) {
                throw new CannotAcquireLockException("Advisory kilit zaman aşımına uğradı.", error);
            }
            throw error;
        }
    }

    private static String gameKey(UUID gameId) {
        return "ltz.game-identity.game:" + gameId;
    }

    public Optional<Operation> find(UUID operationId) {
        return jdbc.query(SELECT_OPERATION + " WHERE operation_id = ?",
                (rs, _) -> map(rs), operationId).stream().findFirst();
    }

    public Optional<Operation> findByKey(String idempotencyKey) {
        return jdbc.query(SELECT_OPERATION + " WHERE idempotency_key = ?",
                (rs, _) -> map(rs), idempotencyKey).stream().findFirst();
    }

    public void insert(Operation operation) {
        jdbc.update("INSERT INTO game_identity_operations (operation_id, idempotency_key, request_fingerprint, kind, provider,"
                + " external_id, source_game_id, target_game_id, actor_id, evidence, state) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PREPARING')",
                operation.operationId(), operation.idempotencyKey(), operation.fingerprint(), operation.kind(), operation.provider(),
                operation.externalId(), operation.sourceGameId(), operation.targetGameId(), operation.actorId(), operation.evidence());
    }

    public void insertParticipants(UUID operationId, List<String> participants) {
        for (String participant : participants) {
            jdbc.update("INSERT INTO game_identity_operation_participants (operation_id, participant) VALUES (?, ?)",
                    operationId, participant);
        }
    }

    public List<Participant> participants(UUID operationId) {
        return jdbc.query("SELECT " + PARTICIPANT_COLUMNS + " FROM game_identity_operation_participants WHERE operation_id = ?"
                + " ORDER BY participant", (rs, _) -> mapParticipant(rs), operationId);
    }

    /** Verilen oyunlardan herhangi biri için açık (PREPARING) başka bir operasyon var mı? */
    public boolean hasOpenOverlap(UUID gameA, UUID gameB) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM game_identity_operations WHERE state = 'PREPARING'"
                + " AND (source_game_id IN (?, ?) OR target_game_id IN (?, ?)))", Boolean.class, gameA, gameB, gameA, gameB));
    }

    /** Yerel yazma engeli: oyun açık bir operasyonun kaynağı veya hedefi mi? */
    public boolean isBlocked(UUID gameId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM game_identity_operations WHERE state = 'PREPARING'"
                + " AND (source_game_id = ? OR target_game_id = ?))", Boolean.class, gameId, gameId));
    }

    /** Hazırlama sonucunu yazar (yalnız karar henüz yokken). */
    public void markPrepare(UUID operationId, String participant, String state, String error) {
        jdbc.update("UPDATE game_identity_operation_participants SET prepare_state = ?, prepare_error = ?, updated_at = now()"
                + " WHERE operation_id = ? AND participant = ?", state, error, operationId, participant);
    }

    /**
     * Kalıcı karar: yalnız PREPARING iken ve yalnız bir kez. {@code false} dönerse karar zaten verilmiştir ve değişmez.
     * ABORTED için neden zorunludur.
     */
    public boolean decide(UUID operationId, String state, String abortReason) {
        return jdbc.update("UPDATE game_identity_operations SET state = ?, abort_reason = ?, decision_version = 1, decided_at = now(),"
                + " updated_at = now(), version = version + 1 WHERE operation_id = ? AND state = 'PREPARING'",
                state, abortReason, operationId) == 1;
    }

    /** Karar işlemi için satırı kilitler ve güncel halini verir. */
    public Optional<Operation> lockForDecision(UUID operationId) {
        return jdbc.query(SELECT_OPERATION + " WHERE operation_id = ? FOR UPDATE",
                (rs, _) -> map(rs), operationId).stream().findFirst();
    }

    /**
     * Kiralama: kimse tutmuyorsa (ya da süresi dolduysa) alır ve çit (fence) değerini artırır. Çit, eski işçinin yeni işçiden sonra
     * teslim sonucu yazmasını engeller.
     */
    public Optional<Long> claim(UUID operationId, String owner, Duration ttl) {
        return jdbc.query("UPDATE game_identity_operations SET lease_owner = ?, lease_until = now() + ?::interval, fence = fence + 1"
                + " WHERE operation_id = ? AND (lease_until IS NULL OR lease_until < now()) RETURNING fence",
                (rs, _) -> rs.getLong(1), owner, ttl.toSeconds() + " seconds", operationId).stream().findFirst();
    }

    public void release(UUID operationId, long fence) {
        jdbc.update("UPDATE game_identity_operations SET lease_owner = NULL, lease_until = NULL WHERE operation_id = ? AND fence = ?",
                operationId, fence);
    }

    /** Karar bekleyen ve {@code staleAfter} süresinden eski açık operasyonlar (en eskiden başlayarak). */
    public List<UUID> staleOpen(Duration staleAfter, int limit) {
        return jdbc.queryForList("SELECT operation_id FROM game_identity_operations WHERE state = 'PREPARING'"
                + " AND updated_at < clock_timestamp() - make_interval(secs => ?)"
                + " ORDER BY updated_at, operation_id LIMIT ?",
                UUID.class, staleAfter.toMillis() / 1000.0, limit);
    }

    /** Kararı verilmiş fakat en az bir katılımcıya teslimi tamamlanmamış operasyonlar. */
    public List<UUID> undelivered(int limit) {
        return jdbc.queryForList("SELECT o.operation_id FROM game_identity_operations o WHERE o.state <> 'PREPARING' AND EXISTS ("
                + "SELECT 1 FROM game_identity_operation_participants p WHERE p.operation_id = o.operation_id AND p.finalize_state = 'PENDING'"
                + " AND (p.next_attempt_at IS NULL OR p.next_attempt_at <= clock_timestamp())) ORDER BY o.decided_at, o.operation_id LIMIT ?",
                UUID.class, limit);
    }

    /** Teslim onayı; yalnız kiralamanın çiti hâlâ geçerliyse yazılır. */
    public boolean markDelivered(UUID operationId, String participant, long fence) {
        return jdbc.update("UPDATE game_identity_operation_participants p SET finalize_state = 'ACKED', last_error = NULL,"
                + " next_attempt_at = NULL, updated_at = now() WHERE p.operation_id = ? AND p.participant = ?"
                + " AND (SELECT o.fence FROM game_identity_operations o WHERE o.operation_id = p.operation_id) = ?",
                operationId, participant, fence) == 1;
    }

    public boolean markDeliveryFailed(UUID operationId, String participant, long fence, String error, Duration delay) {
        return jdbc.update("UPDATE game_identity_operation_participants p SET finalize_attempts = finalize_attempts + 1, last_error = ?,"
                + " next_attempt_at = clock_timestamp() + make_interval(secs => ?), updated_at = now()"
                + " WHERE p.operation_id = ? AND p.participant = ? AND p.finalize_state = 'PENDING'"
                + " AND (SELECT o.fence FROM game_identity_operations o WHERE o.operation_id = p.operation_id) = ?",
                error, delay.toMillis() / 1000.0, operationId, participant, fence) == 1;
    }

    private static Operation map(ResultSet rs) throws SQLException {
        int version = rs.getInt("decision_version");
        Integer decisionVersion = rs.wasNull() ? null : version;
        return new Operation(rs.getObject("operation_id", UUID.class), rs.getString("idempotency_key"),
                rs.getString("request_fingerprint"), rs.getString("kind"), rs.getString("provider"), rs.getString("external_id"),
                rs.getObject("source_game_id", UUID.class), rs.getObject("target_game_id", UUID.class),
                rs.getObject("actor_id", UUID.class), rs.getString("evidence"), rs.getString("state"), rs.getString("abort_reason"),
                decisionVersion, rs.getLong("fence"), rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("updated_at").toInstant());
    }

    private static Participant mapParticipant(ResultSet rs) throws SQLException {
        Timestamp next = rs.getTimestamp("next_attempt_at");
        return new Participant(rs.getObject("operation_id", UUID.class), rs.getString("participant"), rs.getString("prepare_state"),
                rs.getString("prepare_error"), rs.getString("finalize_state"), rs.getInt("finalize_attempts"),
                next == null ? null : next.toInstant(), rs.getString("last_error"), rs.getBoolean("due"));
    }
}
