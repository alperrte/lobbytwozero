package com.ltz.hardware.infrastructure.messaging.outbox;

import com.ltz.hardware.domain.enums.HardwareModerationEventType;
import com.ltz.hardware.domain.enums.HardwareModerationTargetType;
import com.ltz.hardware.domain.event.HardwareModerationEvent.Reported;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.SqlArrayValue;
import org.springframework.stereotype.Repository;

/**
 * Outbox teslim tarafının sorguları: satır sahiplenme, sonuç işaretleme ve henüz olaya dönüşmemiş (veya eski
 * biçimli) raporların okunması. Yalnız alıcısı olan olay türleri sahiplenilir.
 */
@Repository
public class HardwareOutboxDeliveryStore {
    /** Vadesi gelmiş, teslim edilebilir satır koşulu; parametreler tür dizisi ve şimdiki zamandır. */
    private static final String DUE = "status='PENDING' AND event_type=ANY(?::text[]) "
            + "AND (next_attempt_at IS NULL OR next_attempt_at<=?)";
    private static final String REVIEW_REPORTS = """
            SELECT r.id,r.review_id AS target_id,v.user_id AS author_id,r.reporter_id,r.reason,r.details,r.created_at
            FROM hardware_review_reports r JOIN hardware_reviews v ON v.id=r.review_id
            """;
    private final JdbcTemplate jdbc;

    public HardwareOutboxDeliveryStore(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /**
     * Vadesi gelmiş en çok {@code limit} olayı sahiplenir: {@code SKIP LOCKED} ile başka örneklerle
     * çakışmaz, {@code lease} süresince yeniden seçilmez. Sonuç olay zamanına göre sıralıdır.
     */
    public List<HardwareOutboxDelivery> claimDue(int limit, Duration lease) {
        var now = Instant.now();
        var claimed = jdbc.query("UPDATE outbox_events SET next_attempt_at=? WHERE id IN (SELECT id FROM outbox_events WHERE "
                        + DUE + " ORDER BY occurred_at,id LIMIT ? FOR UPDATE SKIP LOCKED) "
                        + "RETURNING id,event_type,attempts,occurred_at,payload::text AS envelope",
                (row, index) -> new HardwareOutboxDelivery(row.getObject("id", UUID.class),
                        HardwareModerationEventType.fromWireName(row.getString("event_type")), row.getInt("attempts"),
                        row.getTimestamp("occurred_at").toInstant(), row.getString("envelope")),
                Timestamp.from(now.plus(lease)), routableTypes(), Timestamp.from(now), limit);
        return claimed.stream().sorted(Comparator.comparing(HardwareOutboxDelivery::occurredAt)).toList();
    }

    /** Gönderilmeyi bekleyen olay var mı; satırları değiştirmez. */
    public boolean hasDue() {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM outbox_events WHERE " + DUE + ")",
                Boolean.class, routableTypes(), Timestamp.from(Instant.now())));
    }

    public void markSent(UUID id) {
        jdbc.update("UPDATE outbox_events SET status='SENT',sent_at=now(),next_attempt_at=NULL,attempts=attempts+1 WHERE id=?", id);
    }

    /**
     * Yeniden deneme hakkı tükenen ya da kalıcı reddedilen olayı terminal FAILED durumuna alır. Satır silinmez
     * (veri kaybı olmaz, sorun incelenebilir); yeniden denenmez ve outbox kotasına sayılmaz.
     */
    public void markFailed(UUID id) {
        jdbc.update("UPDATE outbox_events SET status='FAILED',next_attempt_at=NULL,attempts=attempts+1 WHERE id=?", id);
    }

    /** Alıcıya gönderilecek içeriği kalmayan olayı kuyruktan çıkarır; SENT sayılmaz. */
    public void markUnrouted(UUID id) {
        jdbc.update("UPDATE outbox_events SET status='UNROUTED',next_attempt_at=NULL WHERE id=?", id);
    }

    /** Başarısız denemeyi sayar ve olayı {@code next} zamanına erteler. */
    public void retry(UUID id, Instant next) {
        jdbc.update("UPDATE outbox_events SET next_attempt_at=?,attempts=attempts+1 WHERE id=?", Timestamp.from(next), id);
    }

    /** Deneme saymadan erteler (alıcıya hiç ulaşılmadığında). */
    public void defer(UUID id, Instant next) {
        jdbc.update("UPDATE outbox_events SET next_attempt_at=? WHERE id=?", Timestamp.from(next), id);
    }

    /** Eski biçimli {@code ContentReported} satırının bağlı olduğu rapor; rapor silinmişse boştur. */
    public Optional<Reported> linkedReviewReport(UUID eventId) {
        return jdbc.query(REVIEW_REPORTS + " WHERE r.outbox_event_id=?",
                reported(HardwareModerationTargetType.HARDWARE_REVIEW), eventId).stream().findFirst();
    }

    /** Görünür incelemelerin bekleyen ve outbox bağlantısı olmayan raporları; satırlar kilitlenir. */
    public List<Reported> unqueuedReviewReports(long limit) {
        return jdbc.query(REVIEW_REPORTS + " WHERE r.status='PENDING' AND r.outbox_event_id IS NULL AND v.status='VISIBLE' "
                        + "ORDER BY r.created_at,r.id LIMIT ? FOR UPDATE OF r SKIP LOCKED",
                reported(HardwareModerationTargetType.HARDWARE_REVIEW), limit);
    }

    /** Görünür gönderilerin henüz kuyruğa alınmamış bekleyen raporları; yorum raporları dışarıdadır. */
    public List<Reported> unqueuedDealReports(long limit) {
        return jdbc.query("""
                SELECT r.id,r.post_id AS target_id,p.author_id,r.reporter_id,r.reason,r.details,r.created_at
                FROM hardware_deal_reports r JOIN hardware_deal_posts p ON p.id=r.post_id
                WHERE r.status='PENDING' AND r.comment_id IS NULL AND r.queued_at IS NULL AND p.status='VISIBLE'
                ORDER BY r.created_at,r.id LIMIT ? FOR UPDATE OF r SKIP LOCKED
                """, reported(HardwareModerationTargetType.DEAL_POST), limit);
    }

    public void linkReviewReport(UUID reportId, UUID eventId) {
        jdbc.update("UPDATE hardware_review_reports SET outbox_event_id=?,version=version+1 WHERE id=?", eventId, reportId);
    }

    public void markDealReportQueued(UUID reportId) {
        jdbc.update("UPDATE hardware_deal_reports SET queued_at=now(),version=version+1 WHERE id=?", reportId);
    }

    private static RowMapper<Reported> reported(HardwareModerationTargetType targetType) {
        return (row, index) -> new Reported(row.getObject("id", UUID.class), targetType,
                row.getObject("target_id", UUID.class), row.getObject("author_id", UUID.class),
                row.getObject("reporter_id", UUID.class), row.getString("reason"), row.getString("details"),
                row.getTimestamp("created_at").toInstant());
    }

    private static SqlArrayValue routableTypes() {
        return new SqlArrayValue("text", Stream.of(HardwareModerationEventType.CONTENT_REPORTED,
                        HardwareModerationEventType.CONTENT_REMOVED, HardwareModerationEventType.DECISION_APPLIED)
                .map(HardwareModerationEventType::wireName).toArray());
    }
}
