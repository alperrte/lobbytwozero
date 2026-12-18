package com.ltz.admin.infrastructure.persistence.repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Rapor alındı kaydı ve inbox tabloları (V161). Yazmalar tek SQL cümlesidir ({@code ON CONFLICT}), bu yüzden ORM yerine
 * {@link JdbcClient} kullanılır. Moderasyon durumu burada tutulmaz.
 */
@Repository
public class ContentReportRepository {

    /** Kaynak servisin raporu; kişisel alanlar (raporlayan, içerik sahibi, serbest metin) bilinçli olarak yoktur. */
    public record Receipt(UUID reportId, String sourceService, String targetType, UUID targetId, String reason,
                          Instant reportedAt) {
    }

    private final JdbcClient jdbc;

    public ContentReportRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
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

    /** Aynı rapor ikinci kez (yeni olay kimliğiyle bile) yazılmaz; ilk kayıt korunur. */
    public void addReceipt(Receipt receipt, UUID sourceEventId, Instant now) {
        jdbc.sql("insert into content_report_receipts (report_id, source_service, target_type, target_id, reason, "
                        + "reported_at, source_event_id, received_at) "
                        + "values (:report, :source, :targetType, :target, :reason, :reportedAt, :event, :now) "
                        + "on conflict do nothing")
                .param("report", receipt.reportId())
                .param("source", receipt.sourceService())
                .param("targetType", receipt.targetType())
                .param("target", receipt.targetId())
                .param("reason", receipt.reason())
                .param("reportedAt", utc(receipt.reportedAt()))
                .param("event", sourceEventId)
                .param("now", utc(now))
                .update();
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
