package com.ltz.notification.infrastructure.persistence.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * {@code notification_preferences}. Kayıt yoksa tür açıktır; yalnız kullanıcının değiştirdiği tercihler saklanır.
 */
@Repository
public class NotificationPreferenceJdbcRepository {

	private static final String USER_ID = "userId";
	private static final String CHANNEL = "channel";

	private final JdbcClient jdbc;

	public NotificationPreferenceJdbcRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** Verilen kullanıcılardan bu tür ve kanal için bildirimi kapatmış olanlar. */
	public Set<UUID> disabledUsers(Collection<UUID> userIds, String type, String channel) {
		if (userIds.isEmpty()) {
			return Set.of();
		}
		return new HashSet<>(jdbc.sql("""
				select user_id from notification_preferences
				where type = :type and channel = :channel and enabled = false
				  and user_id = any(cast(:userIds as uuid[]))
				""")
				.param("type", type)
				.param(CHANNEL, channel)
				.param("userIds", NotificationJdbcRepository.uuidArray(userIds))
				.query(UUID.class)
				.list());
	}

	/** Kullanıcının kaydedilmiş tercihleri: tür → açık mı. */
	public Map<String, Boolean> find(UUID userId, String channel) {
		return jdbc.sql("select type, enabled from notification_preferences where user_id = :userId and channel = :channel")
				.param(USER_ID, userId)
				.param(CHANNEL, channel)
				.query((rs, rowNum) -> Map.entry(rs.getString("type"), rs.getBoolean("enabled")))
				.list().stream()
				.collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
	}

	public void upsert(UUID userId, String type, String channel, boolean enabled, Instant now) {
		jdbc.sql("""
				insert into notification_preferences (user_id, type, channel, enabled, updated_at, version)
				values (:userId, :type, :channel, :enabled, :now, 0)
				on conflict (user_id, type, channel)
				do update set enabled = excluded.enabled, updated_at = excluded.updated_at,
				              version = notification_preferences.version + 1
				""")
				.param(USER_ID, userId)
				.param("type", type)
				.param(CHANNEL, channel)
				.param("enabled", enabled)
				.param("now", NotificationJdbcRepository.utc(now))
				.update();
	}

	public int deleteByUser(UUID userId) {
		return jdbc.sql("delete from notification_preferences where user_id = :userId").param(USER_ID, userId).update();
	}
}
