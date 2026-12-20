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

import com.ltz.notification.domain.enums.HardwareRemovalType;

/**
 * Bildirim, inbox ve silinen hesap tabloları (docs/database.md §3.17). Yazmalar tek SQL cümlesidir ({@code ON CONFLICT}), bu yüzden ORM yerine
 * {@link JdbcClient} kullanılır. Kullanıcıya ait her sorgu {@code user_id} ile sınırlıdır (IDOR).
 */
@Repository
public class NotificationRepository {

    /**
     * Bir bildirim satırı; {@code event} yalnız etkinlik, {@code community} yalnız topluluk, {@code news} yalnız haber,
     * {@code hardware} yalnız donanım kaldırma bildirimlerinde doludur.
     */
    public record Row(UUID id, String type, UUID subjectId, String conversationType, UUID actorId, int count,
                      boolean read, Instant createdAt, Instant updatedAt, EventDetails event,
                      CommunityDetails community, NewsDetails news, HardwareDetails hardware) {
    }

    private static final String RECIPIENT = "recipient";
    private static final String TITLE_KEY = "titleKey";
    private static final String TARGET = "target";
    private static final String ACTOR = "actor";
    private static final String EVENT = "event";
    private static final String NOW = "now";

    private static final String LATEST_ORIGIN = "actor_id = excluded.actor_id, "
            + "source_event_id = excluded.source_event_id, updated_at = excluded.updated_at";

    /**
     * Bildirimin alıcısı, aktörü, kaynak olayı ve zamanı; her eklemede bağlanır.
     *
     * @param recipientId bildirimi alacak hesap
     * @param actorId     bildirimi doğuran hesap; moderasyon bildiriminde {@code null}
     * @param sourceEventId kaynak olay ({@code eventId}); aynı olay aynı alıcıya iki kez yazılmaz
     * @param at          olayın işlendiği an
     */
    public record Origin(UUID recipientId, UUID actorId, UUID sourceEventId, Instant at) {
    }

    /**
     * Etkinlik bildiriminin anlık görüntüsü (event-service). {@code minutesUntilStart} yalnız hatırlatmada,
     * {@code scheduleChanged} yalnız güncellemede; zamanlar hatırlatmada ve tarihi değişen güncellemede doludur.
     */
    public record EventDetails(String title, Instant startsAt, Instant endsAt, Integer minutesUntilStart,
                               Boolean scheduleChanged) {
    }

    /**
     * Topluluk bildiriminin hedefi (community-service). {@code commentId} ve {@code reply} yalnız yorum bildiriminde
     * doludur; {@code reply} alıcının kendi yorumuna yanıt geldiğini belirtir. İçerik metni saklanmaz.
     */
    public record CommunityDetails(UUID postId, UUID commentId, Boolean reply) {
    }

    /**
     * Haber bildiriminin hedefi (content-service): haber ve (yorum bildiriminde) yorum. {@code reply} alıcının kendi
     * yorumuna yanıt geldiğini belirtir. İçerik metni saklanmaz.
     */
    public record NewsDetails(UUID contentId, UUID commentId, Boolean reply) {
    }

    /**
     * Kaldırılan donanım içeriğinin gösterim adı: inceleme bildiriminde {@code productName}, indirim gönderisi
     * bildiriminde {@code dealTitle} doludur.
     */
    public record HardwareDetails(String productName, String dealTitle) {
    }

    private static final String EVENT_PREFIX = "EVENT_";
    private static final String COMMUNITY_PREFIX = "POST_";
    private static final String NEWS_PREFIX = "NEWS_";

    private static final String SELECT = "select id, type, target_id, params ->> 'conversationType' as "
            + "conversation_type, actor_id, (params ->> 'count')::int as item_count, read_at, created_at, updated_at, "
            + "params ->> 'eventTitle' as event_title, params ->> 'startsAt' as event_starts_at, "
            + "params ->> 'endsAt' as event_ends_at, (params ->> 'minutesUntilStart')::int as event_minutes, "
            + "(params ->> 'scheduleChanged')::boolean as event_schedule_changed, "
            + "params ->> 'commentId' as community_comment_id, (params ->> 'reply')::boolean as community_reply, "
            + "params ->> 'productName' as hardware_product_name, params ->> 'dealTitle' as hardware_deal_title "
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

    private static final String MARK_ALL_READ = "update notifications set read_at = :now "
            + "where user_id = :recipient and read_at is null";
    private static final String MARK_ALL_READ_FOR_SUBJECT = MARK_ALL_READ + " and target_id = :subject";

    /** Boş alanlar saklanmaz; {@code count} diğer bildirimlerle aynı anlamdadır (okunmadan biriken olay sayısı). */
    private static final String EVENT_PARAMS = "jsonb_strip_nulls(jsonb_build_object("
            + "'eventTitle', cast(:title as text), 'startsAt', cast(:startsAt as text), "
            + "'endsAt', cast(:endsAt as text), 'minutesUntilStart', cast(:minutes as integer), "
            + "'scheduleChanged', cast(:scheduleChanged as boolean), 'count', 1))";

    /** Yorum kimliği ve yanıt bilgisi; oy bildiriminde yalnız sayaç kalır. */
    private static final String COMMUNITY_PARAMS = "jsonb_strip_nulls(jsonb_build_object("
            + "'commentId', cast(:comment as text), 'reply', cast(:reply as boolean), 'count', 1))";

    /**
     * Hedef bazlı birleştirme: aynı hedef ve türde okunmamış satır varsa yeni satır açılmaz
     * ({@code ux_notifications_unread_target}). Topluluk (V155) ve haber (V156) yorum bildirimleri ile donanım kaldırma
     * bildirimleri (V157) bu kuralın dışındadır; koşul indeksin koşuluyla aynı olmalıdır ki PostgreSQL indeksi çakışma
     * hedefi olarak bulsun.
     */
    private static final String MERGE_UNREAD = "on conflict (user_id, type, target_id) where read_at is null "
            + "and type not in ('POST_COMMENTED', 'NEWS_COMMENTED', 'HARDWARE_REVIEW_REMOVED', 'DEAL_POST_REMOVED') ";

    /** Okunmamış satırın sayacını artırır; mevcut parametreler korunur (mesaj, arkadaşlık). */
    private static final String COUNT_UP = MERGE_UNREAD + "do update set params = jsonb_set(notifications.params, "
            + "'{count}', to_jsonb((notifications.params ->> 'count')::int + 1)), " + LATEST_ORIGIN;

    /** Okunmamış satıra son olayın parametrelerini yazar ve sayacı artırır (etkinlik, oy). */
    private static final String REFRESH_AND_COUNT_UP = MERGE_UNREAD + "do update set params = excluded.params || "
            + "jsonb_build_object('count', (notifications.params ->> 'count')::int + 1), " + LATEST_ORIGIN;

    private static final String ADD_MESSAGE = insertSql(MESSAGE_PARAMS, COUNT_UP);
    private static final String ADD_FRIEND = insertSql(FRIEND_PARAMS, COUNT_UP);
    private static final String ADD_EVENT = insertSql(EVENT_PARAMS, REFRESH_AND_COUNT_UP);
    /** Son aktörün art arda tekrar eden oyu sayacı artırmaz. */
    private static final String ADD_VOTE = insertSql(COMMUNITY_PARAMS,
            REFRESH_AND_COUNT_UP + " where notifications.actor_id <> excluded.actor_id");
    private static final String IGNORE_SAME_EVENT = "on conflict (user_id, source_event_id) do nothing";

    /** Yorum ve yanıt birleştirilmez (V155); aynı olay ikinci kez gelirse yeni satır açılmaz. */
    private static final String ADD_COMMENT = insertSql(COMMUNITY_PARAMS, IGNORE_SAME_EVENT);
    /** Kaldırma bildirimi birleştirilmez (V157). */
    private static final String ADD_HARDWARE_REMOVAL = insertSql("jsonb_strip_nulls(jsonb_build_object("
            + "'productName', cast(:productName as text), 'dealTitle', cast(:dealTitle as text), 'count', 1))",
            IGNORE_SAME_EVENT);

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
                .param(NOW, utc(now))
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

    private void add(UUID recipientId, Draft draft, UUID actorId, UUID eventId, Instant now) {
        insert(draft.sql(), new Origin(recipientId, actorId, eventId, now), draft.type(), draft.titleKey(),
                draft.targetType(), draft.targetId())
                .params(draft.extra())
                .update();
    }

    /** Ekleme cümlesinin ortak alanlarını bağlar; {@code sql} yalnız bu sınıftaki {@code ADD_*} sabitlerinden gelir. */
    private JdbcClient.StatementSpec insert(String sql, Origin origin, String type, String titleKey, String targetType,
                                            UUID targetId) {
        return jdbc.sql(sql)
                .param("id", UUID.randomUUID())
                .param(RECIPIENT, origin.recipientId())
                .param("type", type)
                .param(TITLE_KEY, titleKey)
                .param("targetType", targetType)
                .param(TARGET, targetId)
                .param(ACTOR, origin.actorId())
                .param(EVENT, origin.sourceEventId())
                .param(NOW, utc(origin.at()));
    }

    private static String insertSql(String params, String onConflict) {
        return "insert into notifications (id, user_id, type, title_key, params, target_type, target_id, "
                + "source_event_id, actor_id, created_at, updated_at) "
                + "select :id, :recipient, :type, :titleKey, " + params + ", :targetType, :target, :event, "
                + ":actor, :now, :now "
                + "where not exists (select 1 from erased_accounts where user_id = :recipient) " + onConflict;
    }

    /**
     * Etkinlik bildirimi; hedef etkinliktir. Aynı etkinlik için aynı türde okunmamış satır varsa yeni satır açılmaz: en
     * son olayın bilgisi yazılır ve sayaç artar. Silinmiş alıcı atlanır; değerler her zaman bağlanır.
     */
    public void addEvent(Origin origin, String type, String titleKey, UUID eventId, EventDetails details) {
        insert(ADD_EVENT, origin, type, titleKey, "EVENT", eventId)
                .param("title", details.title())
                .param("startsAt", details.startsAt() == null ? null : details.startsAt().toString(), Types.VARCHAR)
                .param("endsAt", details.endsAt() == null ? null : details.endsAt().toString(), Types.VARCHAR)
                .param("minutes", details.minutesUntilStart(), Types.INTEGER)
                .param("scheduleChanged", details.scheduleChanged(), Types.BOOLEAN)
                .update();
    }

    /**
     * Topluluk bildirimi; hedef gönderidir. Oy bildiriminde aynı gönderi için aynı türde okunmamış satır varsa yeni satır
     * açılmaz: son aktör yazılır ve sayaç artar; son aktörün art arda tekrar eden oyu (ör. oyunu değiştirip geri alan)
     * sayacı artırmaz. Yorum ve yanıt bildirimi birleştirilmez (V155): her yorum kendi satırıdır (kendi yorum kimliği ve
     * zamanı); aynı olay ikinci kez gelirse {@code uq_notifications_user_event} yeni satırı engeller. Silinmiş alıcı
     * atlanır; değerler her zaman bağlanır.
     */
    public void addCommunity(Origin origin, String type, String titleKey, UUID postId, CommunityDetails details) {
        UUID commentId = details.commentId();
        insert(commentId == null ? ADD_VOTE : ADD_COMMENT, origin, type, titleKey, "POST", postId)
                .param("comment", commentId == null ? null : commentId.toString(), Types.VARCHAR)
                .param("reply", details.reply(), Types.BOOLEAN)
                .update();
    }

    /**
     * Haber bildirimi; hedef haberdir (hedef türü {@code NEWS}). Kurallar topluluk bildirimiyle aynıdır: yukarı oy bildirimi
     * haber başına okunmamış tek satırda birleşir ve son aktörün art arda tekrar eden oyu sayacı artırmaz; yorum/yanıt
     * bildirimi birleşmez ve aynı olay ikinci kez gelirse yeni satır açılmaz. Silinmiş alıcı atlanır.
     */
    public void addNews(Origin origin, String type, String titleKey, UUID contentId, NewsDetails details) {
        UUID commentId = details.commentId();
        insert(commentId == null ? ADD_VOTE : ADD_COMMENT, origin, type, titleKey, "NEWS", contentId)
                .param("comment", commentId == null ? null : commentId.toString(), Types.VARCHAR)
                .param("reply", details.reply(), Types.BOOLEAN)
                .update();
    }

    /**
     * Moderasyonla kaldırma bildirimi; hedef incelemede ürün, gönderide gönderinin kendisidir. Birleştirilmez: her
     * kaldırma kendi satırıdır. Silinmiş alıcı atlanır.
     */
    public void addHardwareRemoval(Origin origin, HardwareRemovalType removal, UUID targetId, HardwareDetails details) {
        insert(ADD_HARDWARE_REMOVAL, origin, removal.notificationType(), removal.titleKey(), removal.targetType(),
                targetId)
                .param("productName", details.productName(), Types.VARCHAR)
                .param("dealTitle", details.dealTitle(), Types.VARCHAR)
                .update();
    }

    /** Kabul edilen isteğin "istek geldi" bildirimi okunmuş sayılır. */
    public void markFriendRequestRead(UUID recipientId, UUID senderId, Instant now) {
        jdbc.sql("update notifications set read_at = :now where user_id = :recipient and type = 'FRIEND_REQUEST' "
                        + "and target_id = :sender and read_at is null")
                .param(NOW, utc(now))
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
                .param(NOW, utc(now))
                .param("id", id)
                .param(RECIPIENT, recipientId)
                .update() == 1;
    }

    public void markAllRead(UUID recipientId, UUID subjectId, Instant now) {
        var query = jdbc.sql(subjectId != null ? MARK_ALL_READ_FOR_SUBJECT : MARK_ALL_READ)
                .param(NOW, utc(now)).param(RECIPIENT, recipientId);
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
                .param(NOW, utc(now))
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
                type.startsWith(EVENT_PREFIX) ? event(set) : null,
                type.startsWith(COMMUNITY_PREFIX) ? community(set) : null,
                type.startsWith(NEWS_PREFIX) ? news(set) : null,
                HardwareRemovalType.isRemovalNotification(type) ? hardware(set) : null);
    }

    private static NewsDetails news(ResultSet set) throws SQLException {
        String comment = set.getString("community_comment_id");
        return new NewsDetails(set.getObject("target_id", UUID.class),
                comment == null ? null : UUID.fromString(comment), set.getObject("community_reply", Boolean.class));
    }

    private static HardwareDetails hardware(ResultSet set) throws SQLException {
        return new HardwareDetails(set.getString("hardware_product_name"), set.getString("hardware_deal_title"));
    }

    private static CommunityDetails community(ResultSet set) throws SQLException {
        String comment = set.getString("community_comment_id");
        return new CommunityDetails(set.getObject("target_id", UUID.class),
                comment == null ? null : UUID.fromString(comment), set.getObject("community_reply", Boolean.class));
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
