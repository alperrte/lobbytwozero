package com.ltz.community.infrastructure.persistence.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * GAME-26 katılımcı kaydı. Kalıcı oyun kilidi, transaction kapsamlı PostgreSQL advisory kilididir: hazırlama özel (exclusive),
 * yeni referans yazan yollar paylaşımlı (shared) alır. İlişki henüz yokken de kilitlenebildiği için "sayım sonrası yeni yazım"
 * yarışı oluşamaz. Kilitler yalnız çağıranın transaction'ı içinde geçerlidir ve bitişte kendiliğinden kalkar.
 */
@Repository
public class GameIdentityOperationRepository {
	private static final String COLUMNS = "operation_id, kind, source_game_id, target_game_id, state, reject_reason,"
			+ " decision_version, source_references, target_references, updated_at";

	private final JdbcTemplate jdbc;

	public GameIdentityOperationRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

	/** Bu transaction'daki kilit beklemelerini sınırlar; HTTP açıkken süresiz kilit bekleyişi olmaz. */
	public void limitLockWait() {
		jdbc.queryForObject("SELECT set_config('lock_timeout', '2000ms', true)", String.class);
	}

	/** Operasyona özel işlem kapsamlı advisory kilit alır; aynı operasyonun eşzamanlı çağrılarını sıraya sokar. */
	public void lockOperation(UUID operationId) {
		jdbc.queryForObject("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))::text", String.class, "ltz.game-identity.operation:" + operationId);
	}

	/** Oyun kilidini özel alır (hazırlama); oyuna yeni ilişki yazan yolların paylaşımlı kilitlerini bekletir. */
	public void lockGameExclusive(UUID gameId) {
		jdbc.queryForObject("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))::text", String.class, gameKey(gameId));
	}

	/** Oyun kilidini paylaşımlı alır (yeni ilişki yazan yollar); hazırlama sürerken bekler. */
	public void lockGameShared(UUID gameId) {
		jdbc.queryForObject("SELECT pg_advisory_xact_lock_shared(hashtextextended(?, 0))::text", String.class, gameKey(gameId));
	}

	private static String gameKey(UUID gameId) { return "ltz.game-identity.game:" + gameId; }

	/** Operasyon kaydını okur; yoksa boş. */
	public Optional<Stored> find(UUID operationId) {
		return jdbc.query("SELECT " + COLUMNS + " FROM game_identity_operations WHERE operation_id = ?",
				(rs, _) -> map(rs), operationId).stream().findFirst();
	}

	/** Operasyonun türü ve kaynak/hedef oyun çifti. */
	public record Scope(String kind, UUID sourceGameId, UUID targetGameId) { }

	/** Yeni operasyon kaydı ekler (hazırlama sonucu ya da gecikmiş hazırlamayı engelleyen iptal kaydı). */
	public void insert(UUID operationId, Scope scope, String state, String rejectReason, Integer decisionVersion,
			long sourceReferences, long targetReferences) {
		jdbc.update("INSERT INTO game_identity_operations (operation_id, kind, source_game_id, target_game_id, state, reject_reason,"
				+ " decision_version, source_references, target_references) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
				operationId, scope.kind(), scope.sourceGameId(), scope.targetGameId(), state, rejectReason, decisionVersion,
				sourceReferences, targetReferences);
	}

	/** Kaydı kesin karara bağlar (COMMITTED/ABORTED) ve karar sürümünü yazar; engel kalkar. */
	public void decide(UUID operationId, String state, int decisionVersion) {
		jdbc.update("UPDATE game_identity_operations SET state = ?, decision_version = ?, updated_at = clock_timestamp(),"
				+ " version = version + 1 WHERE operation_id = ?", state, decisionVersion, operationId);
	}

	/** Verilen oyunlardan herhangi biri için açık (PREPARED) başka bir operasyon var mı? */
	public boolean hasOpenOperation(UUID gameA, UUID gameB, UUID exceptOperationId) {
		return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM game_identity_operations WHERE state = 'PREPARED'"
				+ " AND operation_id <> ? AND (source_game_id IN (?, ?) OR target_game_id IN (?, ?)))",
				Boolean.class, exceptOperationId, gameA, gameB, gameA, gameB));
	}

	/** Yazma engeli: oyun açık bir operasyonun kaynağı veya hedefi mi? */
	public boolean isBlocked(UUID gameId) {
		return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM game_identity_operations WHERE state = 'PREPARED'"
				+ " AND (source_game_id = ? OR target_game_id = ?))", Boolean.class, gameId, gameId));
	}

	/** Game kararı için sorgulanacak, belirli süredir açık duran operasyonlar (en eskiden başlayarak). */
	public List<Stored> findOpenOlderThan(Instant threshold, int limit) {
		return jdbc.query("SELECT " + COLUMNS + " FROM game_identity_operations WHERE state = 'PREPARED' AND updated_at < ?"
				+ " ORDER BY updated_at, operation_id LIMIT ?", (rs, _) -> map(rs), Timestamp.from(threshold), limit);
	}

	/** Sonuç satırını kayda çevirir; karar sürümü henüz verilmediyse null kalır. */
	private static Stored map(ResultSet rs) throws SQLException {
		int version = rs.getInt("decision_version");
		Integer decisionVersion = rs.wasNull() ? null : version;
		return new Stored(rs.getObject("operation_id", UUID.class), rs.getString("kind"), rs.getObject("source_game_id", UUID.class),
				rs.getObject("target_game_id", UUID.class), rs.getString("state"), rs.getString("reject_reason"),
				decisionVersion, rs.getLong("source_references"), rs.getLong("target_references"));
	}

	/** Kayıtlı operasyon: tür, oyun çifti, durum, ret nedeni, karar sürümü ve kaydedilen referans sayımları. */
	public record Stored(UUID operationId, String kind, UUID sourceGameId, UUID targetGameId, String state, String rejectReason,
			Integer decisionVersion, long sourceReferences, long targetReferences) { }
}
