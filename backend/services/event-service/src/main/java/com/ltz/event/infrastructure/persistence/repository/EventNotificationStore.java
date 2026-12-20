package com.ltz.event.infrastructure.persistence.repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Bildirim alıcılarını ve hatırlatma kayıtlarını okuyan/yazan sorgular. Her sorgu bir etkinlikle ya da sınırlı bir
 * partiyle kısıtlıdır; tablo taraması yapılmaz (katılımlar {@code ux_event_participations_current}, etkinlikler
 * {@code ix_events_open_starts_at} indeksini kullanır).
 */
@Repository
public class EventNotificationStore {

	private static final String EVENT_ID = "eventId";

	/** Hatırlatma zamanı gelmiş (etkinlik, kullanıcı, başlangıç) kaydı. */
	public record DueReminder(UUID eventId, UUID userId, Instant startsAt) {
	}

	/** Teslim anındaki etkinlik durumu (yalnız hatırlatma geçerliliği için). */
	public record EventState(String status, Instant startsAt, Instant endsAt) {
	}

	private final JdbcClient jdbc;

	public EventNotificationStore(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** Etkinliğin şu an geçerli (ACTIVE) katılımcıları. */
	public List<UUID> activeParticipants(UUID eventId) {
		return jdbc.sql("""
				select user_id from event_participations
				where event_id = :eventId and status = 'ACTIVE'
				order by user_id
				""")
				.param(EVENT_ID, eventId)
				.query(UUID.class)
				.list();
	}

	/** Verilen kullanıcılardan etkinlikte hâlâ geçerli (ACTIVE) katılımı olanlar. */
	public List<UUID> stillActive(UUID eventId, Collection<UUID> userIds) {
		if (userIds.isEmpty()) {
			return List.of();
		}
		return jdbc.sql("""
				select user_id from event_participations
				where event_id = :eventId and status = 'ACTIVE' and user_id = any(cast(:userIds as uuid[]))
				order by user_id
				""")
				.param(EVENT_ID, eventId)
				.param("userIds", userIds.stream().map(UUID::toString).collect(Collectors.joining(",", "{", "}")))
				.query(UUID.class)
				.list();
	}

	/** Hatırlatma gönderilmeden önce güncel durumu ve başlangıç zamanını okur. */
	public Optional<EventState> eventState(UUID eventId) {
		return jdbc.sql("select status, starts_at, ends_at from events where id = :eventId")
				.param(EVENT_ID, eventId)
				.query((rs, rowNum) -> new EventState(rs.getString("status"),
						rs.getObject("starts_at", OffsetDateTime.class).toInstant(),
						rs.getObject("ends_at", OffsetDateTime.class).toInstant()))
				.optional();
	}

	/**
	 * Başlangıcı {@code (now, horizon]} aralığında olan, iptal edilmemiş etkinliklerin geçerli katılımcıları için henüz
	 * üretilmemiş hatırlatmaları kaydeder ve kaydedilenleri döndürür. Tekillik birincil anahtardadır; eşzamanlı iki örnek
	 * aynı hatırlatmayı iki kez kaydedemez. En çok {@code batchSize} kayıt işlenir; kalanı sonraki turda alınır.
	 */
	public List<DueReminder> claimDueReminders(Instant now, Instant horizon, int batchSize) {
		return jdbc.sql("""
				with due as (
				    select p.event_id, p.user_id, e.starts_at
				    from events e
				    join event_participations p on p.event_id = e.id and p.status = 'ACTIVE'
				    where e.status in ('PLANNED', 'ACTIVE') and e.starts_at > :now and e.starts_at <= :horizon
				      and not exists (
				          select 1 from event_reminders r
				          where r.event_id = p.event_id and r.user_id = p.user_id and r.starts_at = e.starts_at)
				    order by e.starts_at, p.event_id, p.user_id
				    limit :batchSize)
				insert into event_reminders (event_id, user_id, starts_at, created_at)
				select event_id, user_id, starts_at, :now from due
				on conflict do nothing
				returning event_id, user_id, starts_at
				""")
				.param("now", utc(now))
				.param("horizon", utc(horizon))
				.param("batchSize", batchSize)
				.query((rs, rowNum) -> new DueReminder(rs.getObject("event_id", UUID.class),
						rs.getObject("user_id", UUID.class),
						rs.getObject("starts_at", OffsetDateTime.class).toInstant()))
				.list();
	}

	/** Etkinlik başlıkları (hatırlatma yükü için). */
	public Map<UUID, String> titles(Collection<UUID> eventIds) {
		if (eventIds.isEmpty()) {
			return Map.of();
		}
		return jdbc.sql("select id, title from events where id = any(cast(:ids as uuid[]))")
				.param("ids", eventIds.stream().map(UUID::toString).collect(Collectors.joining(",", "{", "}")))
				.query((rs, rowNum) -> Map.entry(rs.getObject("id", UUID.class), rs.getString("title")))
				.list().stream()
				.collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
	}

	/** Başlangıcı çoktan geçmiş hatırlatma kayıtlarını siler (artık tekrar üretilemezler). */
	public int purgeRemindersStartedBefore(Instant threshold) {
		return jdbc.sql("delete from event_reminders where starts_at < :threshold")
				.param("threshold", utc(threshold))
				.update();
	}

	/** Silinen hesaba ait hatırlatma kayıtlarını kaldırır. */
	public int deleteRemindersOfUser(UUID userId) {
		return jdbc.sql("delete from event_reminders where user_id = :userId").param("userId", userId).update();
	}

	/**
	 * Hesap silme (KD-3): hesabın kimliğini outbox yüklerinden çıkarır. Alıcı listesinden düşülür; işlemi yapan olarak
	 * kayıtlıysa {@code actorId} kaldırılır. Alıcısı kalmayan bekleyen kayıt {@code DISCARDED} olur; böylece silinen
	 * hesaba sonradan bildirim yazılmaz. Outbox kapanan kayıtları 7 günde temizlediği için tarama sınırlıdır.
	 *
	 * @return yükü değişen kayıt sayısı
	 */
	public int scrubOutboxOfUser(UUID userId) {
		int changed = jdbc.sql("""
				update outbox_events
				   set payload = case when payload ->> 'actorId' = :userId then payload - 'actorId' else payload end
				       || jsonb_build_object('recipientIds', coalesce(
				              (select jsonb_agg(recipient) from jsonb_array_elements(payload -> 'recipientIds') recipient
				                where recipient <> to_jsonb(cast(:userId as text))),
				              cast('[]' as jsonb)))
				 where payload -> 'recipientIds' @> jsonb_build_array(cast(:userId as text))
				    or payload ->> 'actorId' = :userId
				""")
				.param("userId", userId.toString())
				.update();
		if (changed > 0) {
			jdbc.sql("""
					update outbox_events set status = 'DISCARDED', sent_at = now(), next_attempt_at = null
					 where status = 'PENDING' and jsonb_array_length(payload -> 'recipientIds') = 0
					""").update();
		}
		return changed;
	}

	private static OffsetDateTime utc(Instant instant) {
		return instant.atOffset(ZoneOffset.UTC);
	}
}
