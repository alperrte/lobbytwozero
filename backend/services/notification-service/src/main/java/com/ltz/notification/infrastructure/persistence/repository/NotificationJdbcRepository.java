package com.ltz.notification.infrastructure.persistence.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * {@code notifications} tablosu. Tüm sorgular kullanıcı kimliğiyle sınırlıdır; başka kullanıcının satırı hiçbir
 * sorguda okunmaz veya değişmez. Ekleme {@code (user_id, source_event_id)} tekilliğine dayanır: aynı olayın tekrar
 * teslimi yeni satır üretmez.
 */
@Repository
public class NotificationJdbcRepository {

	/** Okunmamış sayısı bu değerde kesilir; istemci "99+" gösterir, büyük sayım yapılmaz. */
	public static final int UNREAD_COUNT_CAP = 100;

	private static final String USER_ID = "userId";

	private static final TypeReference<Map<String, Object>> PARAMS_TYPE = new TypeReference<>() {
	};

	/** Liste satırı. */
	public record NotificationRow(UUID id, String type, Map<String, Object> params, String targetType, UUID targetId,
			Instant readAt, Instant createdAt) {
	}

	/** Aynı tür/parametre/hedefe sahip bildirimlerin eklenecek alıcıları. */
	public record NewNotifications(Collection<UUID> userIds, String type, String titleKey, Map<String, Object> params,
			String targetType, UUID targetId, UUID sourceEventId) {
	}

	private final JdbcClient jdbc;
	private final JsonMapper jsonMapper = JsonMapper.builder().build();

	public NotificationJdbcRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** Alıcı başına bir satır ekler; daha önce aynı olaydan bildirim almış alıcı atlanır. Eklenen satır sayısını döner. */
	public int insert(NewNotifications notifications, Instant now) {
		if (notifications.userIds().isEmpty()) {
			return 0;
		}
		return jdbc.sql("""
				insert into notifications (id, user_id, type, title_key, params, target_type, target_id,
				                           source_event_id, created_at)
				select gen_random_uuid(), recipient, :type, :titleKey, cast(:params as jsonb), :targetType, :targetId,
				       :sourceEventId, :now
				from unnest(cast(:userIds as uuid[])) as recipient
				on conflict (user_id, source_event_id) do nothing
				""")
				.param("type", notifications.type())
				.param("titleKey", notifications.titleKey())
				.param("params", toJson(notifications.params()))
				.param("targetType", notifications.targetType())
				.param("targetId", notifications.targetId())
				.param("sourceEventId", notifications.sourceEventId())
				.param("now", utc(now))
				.param("userIds", uuidArray(notifications.userIds()))
				.update();
	}

	/**
	 * En yeniden eskiye keyset sayfası; {@code limit + 1} satır okunur ki sonraki sayfanın varlığı bilinsin.
	 * {@code afterCreatedAt}/{@code afterId} null ise ilk sayfadır.
	 */
	public List<NotificationRow> page(UUID userId, Instant afterCreatedAt, UUID afterId, int limit) {
		if (afterCreatedAt == null) {
			return jdbc.sql("""
					select id, type, cast(params as text) as params, target_type, target_id, read_at, created_at
					from notifications
					where user_id = :userId
					order by created_at desc, id desc
					limit :limit
					""")
					.param(USER_ID, userId)
					.param("limit", limit + 1)
					.query(this::row)
					.list();
		}
		return jdbc.sql("""
				select id, type, cast(params as text) as params, target_type, target_id, read_at, created_at
				from notifications
				where user_id = :userId and (created_at, id) < (:afterCreatedAt, :afterId)
				order by created_at desc, id desc
				limit :limit
				""")
				.param(USER_ID, userId)
				.param("afterCreatedAt", utc(afterCreatedAt))
				.param("afterId", afterId)
				.param("limit", limit + 1)
				.query(this::row)
				.list();
	}

	/** Okunmamış bildirim sayısı, {@link #UNREAD_COUNT_CAP} değerinde kesilir. */
	public int countUnread(UUID userId) {
		Integer unread = jdbc.sql("""
				select count(*) from (
				    select 1 from notifications where user_id = :userId and read_at is null limit :cap) as unread
				""")
				.param(USER_ID, userId)
				.param("cap", UNREAD_COUNT_CAP)
				.query(Integer.class)
				.single();
		return unread == null ? 0 : unread;
	}

	/** Bildirimi okundu yapar; zaten okunduysa değiştirmez. Bildirim kullanıcıya ait değilse {@code false}. */
	public boolean markRead(UUID userId, UUID notificationId, Instant now) {
		jdbc.sql("update notifications set read_at = :now where id = :id and user_id = :userId and read_at is null")
				.param("now", utc(now))
				.param("id", notificationId)
				.param(USER_ID, userId)
				.update();
		return jdbc.sql("select count(*) from notifications where id = :id and user_id = :userId")
				.param("id", notificationId)
				.param(USER_ID, userId)
				.query(Integer.class)
				.optional()
				.filter(count -> count == 1)
				.isPresent();
	}

	/** Kullanıcının tüm okunmamış bildirimlerini okundu yapar; değişen satır sayısını döner. */
	public int markAllRead(UUID userId, Instant now) {
		return jdbc.sql("update notifications set read_at = :now where user_id = :userId and read_at is null")
				.param("now", utc(now))
				.param(USER_ID, userId)
				.update();
	}

	public int deleteByUser(UUID userId) {
		return jdbc.sql("delete from notifications where user_id = :userId").param(USER_ID, userId).update();
	}

	/** Saklama süresi dolmuş bildirimleri parti halinde siler; silinen satır sayısını döner. */
	public int purgeCreatedBefore(Instant threshold, int batchSize) {
		return jdbc.sql("""
				delete from notifications where id in (
				    select id from notifications where created_at < :threshold limit :batchSize)
				""")
				.param("threshold", utc(threshold))
				.param("batchSize", batchSize)
				.update();
	}

	private NotificationRow row(ResultSet rs, int rowNum) throws SQLException {
		OffsetDateTime readAt = rs.getObject("read_at", OffsetDateTime.class);
		return new NotificationRow(
				rs.getObject("id", UUID.class),
				rs.getString("type"),
				fromJson(rs.getString("params")),
				rs.getString("target_type"),
				rs.getObject("target_id", UUID.class),
				readAt == null ? null : readAt.toInstant(),
				rs.getObject("created_at", OffsetDateTime.class).toInstant());
	}

	private String toJson(Map<String, Object> params) {
		try {
			return jsonMapper.writeValueAsString(params);
		} catch (JacksonException exception) {
			throw new IllegalStateException("Notification params could not be serialized", exception);
		}
	}

	private Map<String, Object> fromJson(String json) {
		try {
			return jsonMapper.readValue(json, PARAMS_TYPE);
		} catch (JacksonException exception) {
			throw new IllegalStateException("Stored notification params are not valid JSON", exception);
		}
	}

	/** PostgreSQL dizi metni ({@code {a,b}}); UUID'ler yalnız onaltılık ve tire içerdiğinden kaçış gerekmez. */
	static String uuidArray(Collection<UUID> ids) {
		return ids.stream().map(UUID::toString).collect(Collectors.joining(",", "{", "}"));
	}

	static OffsetDateTime utc(Instant instant) {
		return instant.atOffset(ZoneOffset.UTC);
	}
}
