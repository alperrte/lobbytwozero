package com.ltz.notification.infrastructure.persistence.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Bildirim, inbox ve silinen hesap tabloları (docs/database.md §3.17). Yazmalar tek SQL cümlesidir ({@code ON CONFLICT}), bu yüzden ORM yerine
 * {@link JdbcClient} kullanılır. Kullanıcıya ait her sorgu {@code user_id} ile sınırlıdır (IDOR).
 */
@Repository
public class NotificationRepository {

    /** Bir bildirim satırı; {@code event} yalnız etkinlik bildirimlerinde doludur. */
    public record Row(UUID id, String type, UUID subjectId, String conversationType, UUID actorId, int count,
                      boolean read, Instant createdAt, Instant updatedAt, EventDetails event) {
    }

    private static final String RECIPIENT = "recipient";

    /**
     * Etkinlik bildiriminin anlık görüntüsü (event-service). {@code minutesUntilStart} yalnız hatırlatmada,
     * {@code scheduleChanged} yalnız güncellemede; zamanlar hatırlatmada ve tarihi değişen güncellemede doludur.
     */
    public record EventDetails(String title, Instant startsAt, Instant endsAt, Integer minutesUntilStart,
                               Boolean scheduleChanged) {
    }

    /** Etkinlik bildiriminin alıcıdan bağımsız kısmı: tür, başlık anahtarı, hedef etkinlik ve anlık görüntüsü. */
    public record EventNotice(String type, String titleKey, UUID eventId, EventDetails details) {
    }

    private static final String EVENT_PREFIX = "EVENT_";

    private static final String SELECT = "select id, type, target_id, params ->> 'conversationType' as "
            + "conversation_type, actor_id, (params ->> 'count')::int as item_count, read_at, created_at, updated_at, "
            + "params ->> 'eventTitle' as event_title, params ->> 'startsAt' as event_starts_at, "
            + "params ->> 'endsAt' as event_ends_at, (params ->> 'minutesUntilStart')::int as event_minutes, "
            + "(params ->> 'scheduleChanged')::boolean as event_schedule_changed "
            + "from notifications where user_id = :recipient";
    private static final String UNREAD = " and read_at is null";
    private static final String KEYSET = " and (updated_at, id) < (:beforeAt, :beforeId)";
    private static final String NEWEST_FIRST = " order by updated_at desc, id desc limit :limit";
    private static final String PAGE_ALL = SELECT + NEWEST_FIRST;
    private static final String PAGE_UNREAD = SELECT + UNREAD + NEWEST_FIRST;
    private static final String PAGE_ALL_AFTER = SELECT + KEYSET + NEWEST_FIRST;
    private static final String PAGE_UNREAD_AFTER = SELECT + UNREAD + KEYSET + NEWEST_FIRST;

    private static final String MESSAGE_PARAMS =
            "jsonb_build_object('conversationType', cast(:conversationType as text), 'count', 1)";
    private static final String FRIEND_PARAMS = "jsonb_build_object('count', 1)";
    private static final String ADD_MESSAGE = addSql(MESSAGE_PARAMS);
    private static final String ADD_FRIEND = addSql(FRIEND_PARAMS);

    private static final String MARK_ALL_READ = "update notifications set read_at = :now "
            + "where user_id = :recipient and read_at is null";
    private static final String MARK_ALL_READ_FOR_SUBJECT = MARK_ALL_READ + " and target_id = :subject";

    /** Boş alanlar saklanmaz; {@code count} diğer bildirimlerle aynı anlamdadır (okunmadan biriken olay sayısı). */
    private static final String EVENT_PARAMS = "jsonb_strip_nulls(jsonb_build_object("
            + "'eventTitle', cast(:title as text), 'startsAt', cast(:startsAt as text), "
            + "'endsAt', cast(:endsAt as text), 'minutesUntilStart', cast(:minutes as integer), "
            + "'scheduleChanged', cast(:scheduleChanged as boolean), 'count', 1))";

    private final JdbcClient jdbc;

    public NotificationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Silme ile olay alımı yarışmasın: alımlar paylaşımlı, silme tek başına kilit tutar (transaction sonuna kadar). */
    public void lockForIngest() {
        jdbc.sql("select pg_advisory_xact_lock_shared(hashtext('notification:erasure'))").query().singleRow();
    }

    public void lockForErasure() {
        jdbc.sql("select pg_advisory_xact_lock(hashtext('notification:erasure'))").query().singleRow();
    }

    /** @return olay ilk kez görülüyorsa {@code true} (inbox, docs/database.md §2.4) */
    public boolean rememberEvent(UUID eventId, String eventType, String producer, Instant now) {
        return jdbc.sql("insert into inbox_events (event_id, event_type, producer, processed_at) "
                        + "values (:id, :type, :producer, :now) on conflict (event_id) do nothing")
                .param("id", eventId)
                .param("type", eventType)
                .param("producer", producer)
                .param("now", utc(now))
                .update() == 1;
    }

    public boolean isErased(UUID accountId) {
        return Boolean.TRUE.equals(jdbc.sql("select exists (select 1 from erased_accounts where user_id = :id)")
                .param("id", accountId)
                .query(Boolean.class)
                .single());
    }

    /** Sohbet için okunmamış satır varsa sayacı artırır, yoksa yeni satır açar; silinmiş alıcı atlanır. */
    public void addMessage(UUID recipientId, UUID conversationId, String conversationType, UUID actorId, UUID eventId,
                           Instant now) {
        add(recipientId, new Draft(ADD_MESSAGE, "MESSAGE", "notification.message", "CONVERSATION", conversationId,
                Map.of("conversationType", conversationType)), actorId, eventId, now);
    }

    /** Arkadaşlık bildirimi; hedef karşı tarafın hesabıdır. */
    public void addFriend(UUID recipientId, boolean accepted, UUID actorId, UUID eventId, Instant now) {
        add(recipientId, new Draft(ADD_FRIEND, accepted ? "FRIEND_REQUEST_ACCEPTED" : "FRIEND_REQUEST",
                accepted ? "notification.friendRequestAccepted" : "notification.friendRequest", "USER", actorId,
                Map.of()), actorId, eventId, now);
    }

    /** Eklenecek bildirimin sabit SQL'i ve bağlanacak alanları; SQL yalnız bu sınıftaki sabitlerden gelir. */
    private record Draft(String sql, String type, String titleKey, String targetType, UUID targetId,
                         Map<String, ?> extra) {
    }

    private static String addSql(String params) {
        return "insert into notifications (id, user_id, type, title_key, params, target_type, target_id, "
                + "source_event_id, actor_id, created_at, updated_at) "
                + "select :id, :recipient, :type, :titleKey, " + params + ", :targetType, :target, :event, "
                + ":actor, :now, :now "
                + "where not exists (select 1 from erased_accounts where user_id = :recipient) "
                + "on conflict (user_id, type, target_id) where read_at is null "
                + "do update set params = jsonb_set(notifications.params, '{count}', "
                + "to_jsonb((notifications.params ->> 'count')::int + 1)), actor_id = excluded.actor_id, "
                + "source_event_id = excluded.source_event_id, updated_at = excluded.updated_at";
    }

    private void add(UUID recipientId, Draft draft, UUID actorId, UUID eventId, Instant now) {
        jdbc.sql(draft.sql())
                .params(draft.extra())
                .param("id", UUID.randomUUID())
                .param(RECIPIENT, recipientId)
                .param("type", draft.type())
                .param("titleKey", draft.titleKey())
                .param("targetType", draft.targetType())
                .param("target", draft.targetId())
                .param("actor", actorId)
                .param("event", eventId)
                .param("now", utc(now))
                .update();
    }

    /**
     * Etkinlik bildirimi; hedef etkinliktir. Aynı etkinlik için aynı türde okunmamış satır varsa yeni satır açılmaz: en
     * son olayın bilgisi yazılır ve sayaç artar. Silinmiş alıcı atlanır; değerler her zaman bağlanır.
     */
    public void addEvent(UUID recipientId, EventNotice notice, UUID actorId, UUID sourceEventId, Instant now) {
        EventDetails details = notice.details();
        jdbc.sql("insert into notifications (id, user_id, type, title_key, params, target_type, target_id, "
                        + "source_event_id, actor_id, created_at, updated_at) "
                        + "select :id, :recipient, :type, :titleKey, " + EVENT_PARAMS + ", 'EVENT', :target, "
                        + ":event, :actor, :now, :now "
                        + "where not exists (select 1 from erased_accounts where user_id = :recipient) "
                        + "on conflict (user_id, type, target_id) where read_at is null "
                        + "do update set params = excluded.params || jsonb_build_object('count', "
                        + "(notifications.params ->> 'count')::int + 1), actor_id = excluded.actor_id, "
                        + "source_event_id = excluded.source_event_id, updated_at = excluded.updated_at")
                .param("id", UUID.randomUUID())
                .param(RECIPIENT, recipientId)
                .param("type", notice.type())
                .param("titleKey", notice.titleKey())
                .param("title", details.title())
                .param("startsAt", details.startsAt() == null ? null : details.startsAt().toString(), Types.VARCHAR)
                .param("endsAt", details.endsAt() == null ? null : details.endsAt().toString(), Types.VARCHAR)
                .param("minutes", details.minutesUntilStart(), Types.INTEGER)
                .param("scheduleChanged", details.scheduleChanged(), Types.BOOLEAN)
                .param("target", notice.eventId())
                .param("actor", actorId)
                .param("event", sourceEventId)
                .param("now", utc(now))
                .update();
    }

    /** Kabul edilen isteğin "istek geldi" bildirimi okunmuş sayılır. */
    public void markFriendRequestRead(UUID recipientId, UUID senderId, Instant now) {
        jdbc.sql("update notifications set read_at = :now where user_id = :recipient and type = 'FRIEND_REQUEST' "
                        + "and target_id = :sender and read_at is null")
                .param("now", utc(now))
                .param(RECIPIENT, recipientId)
                .param("sender", senderId)
                .update();
    }

    /** En yeniden eskiye; {@code beforeAt} verilirse ondan sonrakiler (keyset). */
    public List<Row> page(UUID recipientId, boolean unreadOnly, Instant beforeAt, UUID beforeId, int limit) {
        String sql;
        if (beforeAt == null) {
            sql = unreadOnly ? PAGE_UNREAD : PAGE_ALL;
        } else {
            sql = unreadOnly ? PAGE_UNREAD_AFTER : PAGE_ALL_AFTER;
        }
        var query = jdbc.sql(sql).param(RECIPIENT, recipientId).param("limit", limit);
        if (beforeAt != null) {
            query = query.param("beforeAt", utc(beforeAt)).param("beforeId", beforeId);
        }
        return query.query(NotificationRepository::row).list();
    }

    public int unreadCount(UUID recipientId) {
        Integer count = jdbc.sql("select count(*) from notifications where user_id = :recipient and read_at is null")
                .param(RECIPIENT, recipientId)
                .query(Integer.class)
                .single();
        return Objects.requireNonNull(count, "count");
    }

    /** @return satır bu kullanıcınınsa {@code true}; zaten okunmuşsa da {@code true} */
    public boolean markRead(UUID recipientId, UUID id, Instant now) {
        return jdbc.sql("update notifications set read_at = coalesce(read_at, :now) "
                        + "where id = :id and user_id = :recipient")
                .param("now", utc(now))
                .param("id", id)
                .param(RECIPIENT, recipientId)
                .update() == 1;
    }

    public void markAllRead(UUID recipientId, UUID subjectId, Instant now) {
        var query = jdbc.sql(subjectId != null ? MARK_ALL_READ_FOR_SUBJECT : MARK_ALL_READ)
                .param("now", utc(now)).param(RECIPIENT, recipientId);
        if (subjectId != null) {
            query = query.param("subject", subjectId);
        }
        query.update();
    }

    /** Hesabı hem alıcı hem gönderen olarak siler ve gecikmiş olaylara karşı işaretler. İdempotent. */
    public void erase(UUID accountId, Instant now) {
        jdbc.sql("insert into erased_accounts (user_id, erased_at) values (:id, :now) "
                        + "on conflict (user_id) do nothing")
                .param("id", accountId)
                .param("now", utc(now))
                .update();
        jdbc.sql("delete from notifications where user_id = :id or actor_id = :id")
                .param("id", accountId)
                .update();
    }

    public void deleteNotificationsBefore(Instant cutoff) {
        jdbc.sql("delete from notifications where updated_at < :cutoff").param("cutoff", utc(cutoff)).update();
    }

    public void deleteEventsBefore(Instant cutoff) {
        jdbc.sql("delete from inbox_events where processed_at < :cutoff").param("cutoff", utc(cutoff)).update();
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    private static Row row(ResultSet set, int index) throws SQLException {
        String type = set.getString("type");
        return new Row(set.getObject("id", UUID.class), type,
                set.getObject("target_id", UUID.class), set.getString("conversation_type"),
                set.getObject("actor_id", UUID.class), set.getInt("item_count"),
                set.getObject("read_at", OffsetDateTime.class) != null,
                set.getObject("created_at", OffsetDateTime.class).toInstant(),
                set.getObject("updated_at", OffsetDateTime.class).toInstant(),
                type.startsWith(EVENT_PREFIX) ? event(set) : null);
    }

    private static EventDetails event(ResultSet set) throws SQLException {
        return new EventDetails(set.getString("event_title"), instant(set.getString("event_starts_at")),
                instant(set.getString("event_ends_at")), set.getObject("event_minutes", Integer.class),
                set.getObject("event_schedule_changed", Boolean.class));
    }

    private static Instant instant(String value) {
        return value == null ? null : Instant.parse(value);
    }
}
