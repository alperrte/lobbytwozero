package com.ltz.hardware.infrastructure.messaging.outbox;

import com.ltz.hardware.domain.event.HardwareReviewEvent;
import com.ltz.hardware.domain.exception.HardwareDeliveryUnavailableException;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.support.SqlArrayValue;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;

/**
 * Yorum moderasyon olaylarını {@code outbox_events} tablosuna yazar (aggregate türü
 * HARDWARE_REVIEW); teslimat başka bir bileşenin işidir.
 * Olay burada yalnız PENDING olarak kaydedilir, durumu {@code statuses} ile okunur.
 */
@Repository
public class HardwareModerationOutbox {
    /** Serileştirilmiş olay gövdesinin en fazla karakter sayısı. */
    private static final int MAX_EVENT_PAYLOAD_LENGTH = 4096;
    /** Bekleyen veya başarısız olay sayısı bu değere ulaşınca yeni olay kabul edilmez (outbox taşma koruması). */
    private static final long MAX_PENDING_EVENTS = 10_000;
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    public HardwareModerationOutbox(JdbcTemplate jdbc, ObjectMapper mapper) { this.jdbc = jdbc; this.mapper = mapper; }

    /**
     * İş değişikliği ve bu sınırlı PENDING olay aynı çağıran işleme aittir. Gövde en çok
     * {@value #MAX_EVENT_PAYLOAD_LENGTH} karakter olabilir; bekleyen/başarısız olay sayısı
     * {@value #MAX_PENDING_EVENTS} değerine ulaştıysa {@code HardwareDeliveryUnavailableException}
     * fırlatılır. Kapasite denetimi işlem kapsamlı danışma kilidiyle (17 yalnız kilit ad alanı
     * tohumudur) sıralanır, böylece eşzamanlı yazmalar sınırı aşamaz; bu yüzden çağıranın açık bir
     * işlemi olmalıdır.
     */
    public void append(HardwareReviewEvent<?> event) {
        var payload = mapper.writeValueAsString(event);
        if (payload.length() > MAX_EVENT_PAYLOAD_LENGTH) throw new IllegalArgumentException("Olay boyutu sınırı aşıldı");
        jdbc.queryForList("SELECT pg_advisory_xact_lock(hashtextextended('hardware-moderation-outbox',17))");
        Long pending = jdbc.queryForObject("SELECT count(*) FROM outbox_events WHERE status IN ('PENDING','FAILED')", Long.class);
        if (pending != null && pending >= MAX_PENDING_EVENTS) throw new HardwareDeliveryUnavailableException();
        jdbc.update("""
            INSERT INTO outbox_events(id,aggregate_type,aggregate_id,event_type,event_version,payload,occurred_at)
            VALUES (?,'HARDWARE_REVIEW',?,?,?,CAST(? AS jsonb),?)
            """, event.eventId(), event.aggregateId(), event.eventType(), event.eventVersion(), payload,
                java.sql.Timestamp.from(event.occurredAt()));
    }

    /**
     * Verilen olay kimliklerinin outbox durumunu (PENDING, FAILED vb.) döndürür; bulunamayan
     * kimlik haritada yoktur.
     */
    public Map<UUID, String> statuses(Collection<UUID> ids) {
        if (ids.isEmpty()) return Map.of();
        var result = new HashMap<UUID, String>();
        RowCallbackHandler collectStatus = row -> result.put(row.getObject("id", UUID.class), row.getString("status"));
        jdbc.query("SELECT id,status FROM outbox_events WHERE id=ANY(?::uuid[])", collectStatus,
                new SqlArrayValue("uuid", ids.toArray()));
        return result;
    }
}
