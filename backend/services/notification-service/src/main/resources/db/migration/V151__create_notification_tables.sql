-- Uygulama içi bildirimler (FR-NOT; docs/database.md §3.17). Mesaj içeriği ya da kişisel metin saklanmaz: yalnız
-- kimlikler (başka servislerin REF'leri) ve çeviri anahtarı + parametre.
CREATE TABLE notifications (
    id              uuid         PRIMARY KEY,
    user_id         uuid         NOT NULL,
    type            varchar(32)  NOT NULL CHECK (type IN ('MESSAGE')),
    title_key       varchar(128) NOT NULL,
    params          jsonb        NOT NULL,
    target_type     varchar(32)  NOT NULL CHECK (target_type IN ('CONVERSATION')),
    target_id       uuid         NOT NULL,
    source_event_id uuid         NOT NULL,
    -- Bildirimi doğuran hesap; hesap silinince onun adına kalan bildirim de silinir.
    actor_id        uuid         NOT NULL,
    read_at         timestamptz,
    created_at      timestamptz  NOT NULL,
    -- Okunmamış satıra yeni olay eklenince ilerler; liste sırası budur.
    updated_at      timestamptz  NOT NULL,
    CONSTRAINT uq_notifications_user_event UNIQUE (user_id, source_event_id)
);

-- Bir hedef için okunmamış tek satır: yeni olay sayacı artırır.
CREATE UNIQUE INDEX ux_notifications_unread_target ON notifications (user_id, type, target_id)
    WHERE read_at IS NULL;
CREATE INDEX ix_notifications_user_read ON notifications (user_id, read_at, created_at DESC);
CREATE INDEX ix_notifications_user_updated ON notifications (user_id, updated_at DESC, id DESC);
CREATE INDEX ix_notifications_actor ON notifications (actor_id);
CREATE INDEX ix_notifications_updated ON notifications (updated_at);

-- Inbox (docs/database.md §2.4): olaylar en az bir kez teslim edilir, eventId ile tekilleştirilir.
CREATE TABLE inbox_events (
    event_id     uuid         PRIMARY KEY,
    event_type   varchar(128) NOT NULL,
    producer     varchar(64)  NOT NULL,
    processed_at timestamptz  NOT NULL
);
CREATE INDEX ix_inbox_events_processed ON inbox_events (processed_at);

-- Silinen hesaplar: silmeden sonra gelen gecikmiş olay veriyi geri getirmez.
CREATE TABLE erased_accounts (
    user_id   uuid        PRIMARY KEY,
    erased_at timestamptz NOT NULL
);
