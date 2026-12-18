-- Kaynak servislerden gelen içerik raporu olaylarının alındı kaydı (architecture.md §6.3 ContentReported; şimdilik
-- yalnız community-service). Moderasyon durumu, kararı ve denetim kaydı kaynak serviste kalır: burada durum kolonu
-- yoktur, böylece iki serviste çelişen moderasyon kaydı oluşmaz. Kişisel veri (raporlayan, içerik sahibi, serbest
-- metin) saklanmaz; yalnız kimlikler, sabit gerekçe ve zaman.
CREATE TABLE content_report_receipts (
    report_id       uuid         PRIMARY KEY,
    -- Raporu üreten servis; rapor kimliği o servisin REF'idir.
    source_service  varchar(64)  NOT NULL CHECK (source_service IN ('community-service')),
    target_type     varchar(16)  NOT NULL CHECK (target_type IN ('POST', 'COMMENT')),
    target_id       uuid         NOT NULL,
    reason          varchar(32)  NOT NULL CHECK (reason IN ('SPAM', 'HARASSMENT', 'HATE_SPEECH', 'SEXUAL_CONTENT',
                                                           'VIOLENCE', 'ILLEGAL_CONTENT', 'MISINFORMATION', 'OTHER')),
    reported_at     timestamptz  NOT NULL,
    source_event_id uuid         NOT NULL UNIQUE,
    received_at     timestamptz  NOT NULL
);
CREATE INDEX ix_content_report_receipts_target ON content_report_receipts (source_service, target_type, target_id);
CREATE INDEX ix_content_report_receipts_received ON content_report_receipts (received_at DESC);

-- Inbox (docs/database.md §2.4): olaylar en az bir kez teslim edilir, eventId ile tekilleştirilir.
CREATE TABLE inbox_events (
    event_id     uuid         PRIMARY KEY,
    event_type   varchar(128) NOT NULL,
    producer     varchar(64)  NOT NULL,
    processed_at timestamptz  NOT NULL
);
CREATE INDEX ix_inbox_events_processed ON inbox_events (processed_at);
