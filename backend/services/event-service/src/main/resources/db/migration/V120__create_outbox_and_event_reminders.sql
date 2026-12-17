-- Event → Notification bildirim entegrasyonu (NOT-EVT-01/02/03). Event servisinin aralığındaki son sürümdür (V120).
--
-- outbox_events (docs/database.md §2.4): olay, iş verisiyle AYNI transaction'da yazılır; zamanlanmış relay bekleyen
-- olayları notification-service'in POST /internal/events ucuna iletir (en az bir kez teslim; alıcı event_id ile
-- tekilleştirir). §2.4'teki durumlara ek olarak DISCARDED: teslim anında artık geçerli olmayan olay (ör. iptal edilmiş
-- ya da başlangıcı değişmiş etkinliğin hatırlatması) gönderilmeden kapatılır.
create table outbox_events (
    id              uuid         not null,
    aggregate_type  varchar(64)  not null,
    aggregate_id    uuid         not null,
    event_type      varchar(128) not null,
    event_version   integer      not null default 1,
    payload         jsonb        not null,
    occurred_at     timestamptz  not null,
    status          varchar(16)  not null default 'PENDING',
    attempts        integer      not null default 0,
    next_attempt_at timestamptz,
    sent_at         timestamptz,
    constraint pk_outbox_events primary key (id),
    constraint ck_outbox_events_status check (status in ('PENDING', 'SENT', 'FAILED', 'DISCARDED')),
    constraint ck_outbox_events_attempts check (attempts >= 0)
);

-- Relay yalnız teslim zamanı gelmiş PENDING olayları tarar.
create index ix_outbox_events_status_next on outbox_events (status, next_attempt_at);

-- NOT-EVT-01: (etkinlik, kullanıcı, başlangıç zamanı) başına en çok bir hatırlatma. Başlangıç değişirse yeni anahtar
-- oluşur ve yeni zamana göre yeniden planlanır; servis yeniden başlasa da aynı hatırlatma tekrar üretilmez. Katılımdan
-- ayrılıp yeniden katılmak yeni bir katılım satırı açtığından bu kayıt katılım satırına değil kullanıcıya bağlıdır.
create table event_reminders (
    event_id   uuid        not null,
    user_id    uuid        not null,
    starts_at  timestamptz not null,
    created_at timestamptz not null,
    constraint pk_event_reminders primary key (event_id, user_id, starts_at),
    constraint fk_event_reminders_event foreign key (event_id) references events (id) on delete cascade
);

-- Hesap silmede kullanıcının kayıtları ve saklama süresi dolan kayıtların temizliği için.
create index ix_event_reminders_user on event_reminders (user_id);
create index ix_event_reminders_starts_at on event_reminders (starts_at);
