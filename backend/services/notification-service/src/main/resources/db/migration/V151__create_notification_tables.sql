-- notification-service ilk şeması (docs/database.md §3.17, §2.4). Diğer servislerin POST /internal/events ile
-- ilettiği olaylar uygulama içi (IN_APP) bildirime çevrilir. Kullanıcı ve kaynak kimlikleri başka servislerin
-- verisidir: FK değil REF sütunudur.

-- Gelen olayların tekilleştirilmesi: aynı event_id ikinci kez işlenmez.
create table inbox_events (
    event_id     uuid         not null,
    event_type   varchar(128) not null,
    producer     varchar(64)  not null,
    processed_at timestamptz  not null,
    constraint pk_inbox_events primary key (event_id)
);

create index ix_inbox_events_processed_at on inbox_events (processed_at);

-- Alıcı başına bir bildirim. (user_id, source_event_id) tekildir: aynı olay aynı kullanıcıya iki kez bildirim üretmez.
-- params yalnız şablon değişkenlerini taşır (ör. etkinlik adı, başlangıç zamanı); metin istemcide çevrilir.
create table notifications (
    id              uuid         not null,
    user_id         uuid         not null,
    type            varchar(64)  not null,
    title_key       varchar(128) not null,
    params          jsonb        not null default '{}'::jsonb,
    target_type     varchar(32),
    target_id       uuid,
    source_event_id uuid         not null,
    read_at         timestamptz,
    created_at      timestamptz  not null,
    constraint pk_notifications primary key (id),
    constraint uq_notifications_user_source unique (user_id, source_event_id),
    constraint ck_notifications_type check (type ~ '^[A-Z][A-Z0-9_]{0,63}$'),
    constraint ck_notifications_params check (jsonb_typeof(params) = 'object' and pg_column_size(params) <= 4096),
    constraint ck_notifications_target check ((target_type is null) = (target_id is null))
);

-- Kullanıcının listesi (created_at desc, id desc) ve okunmamış sayısı için.
create index ix_notifications_user_created on notifications (user_id, created_at desc, id desc);
create index ix_notifications_user_unread on notifications (user_id) where read_at is null;

-- Kullanıcı tercihleri: kayıt yoksa bildirim türü açıktır (varsayılan enabled).
create table notification_preferences (
    user_id    uuid        not null,
    type       varchar(64) not null,
    channel    varchar(16) not null,
    enabled    boolean     not null,
    updated_at timestamptz not null,
    version    bigint      not null default 0,
    constraint pk_notification_preferences primary key (user_id, type, channel),
    constraint ck_notification_preferences_channel check (channel in ('IN_APP', 'EMAIL'))
);
