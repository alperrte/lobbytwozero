-- Haberler Topluluk sekmesine taşındı (2026-12-19, Nisa onayı: Content için tek dosya V200; V198'den büyük olmalı, Flyway
-- outOfOrder kapalı). Bu dosya altı işi birlikte açar (5 ve 6: 2026-12-20); mevcut tablo ve veriler silinmez, yalnız eklenir/genişletilir.
--
-- 1) Oylama (yukarı/aşağı oy): kişi başına içerik başına TEK oy (PK). Sayaçlar contents satırında tutulur (akış kartı her
--    sayfada oy sayısını okur; sayım sorgusu gerekmez) ve oyla AYNI transaction'da atomik olarak güncellenir.
-- 2) Yorumlar: tek seviye yanıt (parent_id yalnız kök yoruma bağlanır; uygulama kuralı). Yazar kendi yorumunu siler
--    (DELETED, metin temizlenir); moderatör/yönetici kaldırır (REMOVED, metin gösterilmez). author_id başka servisin
--    referansıdır (REF), FK yoktur.
-- 3) Bildirim outbox'ı (docs/database.md §2.4): NewsUpvoted / NewsCommented olayları iş verisiyle aynı transaction'da
--    yazılır ve notification-service'e iletilir. content_upvote_notices bir kişinin bir habere verdiği yukarı oy
--    bildiriminin yalnız ilk kez üretilmesini sağlar (oyu geri alıp yeniden vermek mükerrer bildirim üretmez).
-- 4) Oyun türü kategorileri: kategori kataloğuna yeni GENRE türü ve tohum verisi (referans veri, sabit kimlik).

alter table contents
    add column upvote_count   integer not null default 0,
    add column downvote_count integer not null default 0,
    add column comment_count  integer not null default 0,
    add constraint ck_contents_vote_counts check (upvote_count >= 0 and downvote_count >= 0),
    add constraint ck_contents_comment_count check (comment_count >= 0);

create table content_votes (
    content_id uuid        not null,
    user_id    uuid        not null,
    direction  varchar(4)  not null,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    constraint pk_content_votes primary key (content_id, user_id),
    constraint fk_content_votes_content foreign key (content_id) references contents (id) on delete cascade,
    constraint ck_content_votes_direction check (direction in ('UP', 'DOWN'))
);

-- Hesap silmede kişinin bütün oyları bulunur.
create index ix_content_votes_user_id on content_votes (user_id);

create table content_upvote_notices (
    content_id  uuid        not null,
    user_id     uuid        not null,
    notified_at timestamptz not null,
    constraint pk_content_upvote_notices primary key (content_id, user_id),
    constraint fk_content_upvote_notices_content foreign key (content_id) references contents (id) on delete cascade
);

create index ix_content_upvote_notices_user_id on content_upvote_notices (user_id);

create table content_comments (
    id         uuid          not null,
    content_id uuid          not null,
    parent_id  uuid,
    author_id  uuid          not null,
    body       varchar(2000),
    status     varchar(16)   not null default 'VISIBLE',
    created_at timestamptz   not null,
    updated_at timestamptz   not null,
    version    bigint        not null default 0,
    constraint pk_content_comments primary key (id),
    constraint fk_content_comments_content foreign key (content_id) references contents (id) on delete cascade,
    constraint fk_content_comments_parent foreign key (parent_id) references content_comments (id) on delete cascade,
    constraint ck_content_comments_status check (status in ('VISIBLE', 'DELETED', 'REMOVED')),
    constraint ck_content_comments_body check (
        (status = 'VISIBLE' and body is not null and char_length(btrim(body)) between 1 and 2000)
        or (status = 'DELETED' and body is null)
        or status = 'REMOVED')
);

-- Bir haberin yorumları eskiden yeniye (keyset sayfalama), kişinin yorumları (hesap silme) ve yanıtlar.
create index ix_content_comments_content_created on content_comments (content_id, created_at, id);
create index ix_content_comments_author_id on content_comments (author_id);
create index ix_content_comments_parent_id on content_comments (parent_id) where parent_id is not null;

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
    constraint ck_outbox_events_status check (status in ('PENDING', 'SENT', 'FAILED')),
    constraint ck_outbox_events_attempts check (attempts >= 0)
);

-- Relay yalnız teslim zamanı gelmiş PENDING olayları tarar.
create index ix_outbox_events_status_next on outbox_events (status, next_attempt_at);

alter table content_categories
    drop constraint ck_content_categories_kind,
    add constraint ck_content_categories_kind check (kind in ('PLATFORM', 'TOPIC', 'GENRE'));

insert into content_categories (id, code, kind, name_tr, name_en, sort_order) values
    ('0198d000-0000-7000-8000-000000000031', 'ACTION',        'GENRE', 'Aksiyon',           'Action',          310),
    ('0198d000-0000-7000-8000-000000000032', 'ADVENTURE',     'GENRE', 'Macera',            'Adventure',       320),
    ('0198d000-0000-7000-8000-000000000033', 'RPG',           'GENRE', 'Rol yapma (RPG)',   'Role-playing',    330),
    ('0198d000-0000-7000-8000-000000000034', 'STRATEGY',      'GENRE', 'Strateji',          'Strategy',        340),
    ('0198d000-0000-7000-8000-000000000035', 'SIMULATION',    'GENRE', 'Simülasyon',        'Simulation',      350),
    ('0198d000-0000-7000-8000-000000000036', 'SHOOTER',       'GENRE', 'Nişancı',           'Shooter',         360),
    ('0198d000-0000-7000-8000-000000000037', 'SPORTS',        'GENRE', 'Spor',              'Sports',          370),
    ('0198d000-0000-7000-8000-000000000038', 'RACING',        'GENRE', 'Yarış',             'Racing',          380),
    ('0198d000-0000-7000-8000-000000000039', 'FIGHTING',      'GENRE', 'Dövüş',             'Fighting',        390),
    ('0198d000-0000-7000-8000-000000000040', 'SURVIVAL',      'GENRE', 'Hayatta kalma',     'Survival',        400),
    ('0198d000-0000-7000-8000-000000000041', 'HORROR',        'GENRE', 'Korku',             'Horror',          410),
    ('0198d000-0000-7000-8000-000000000042', 'PUZZLE',        'GENRE', 'Bulmaca',           'Puzzle',          420),
    ('0198d000-0000-7000-8000-000000000043', 'PLATFORMER',    'GENRE', 'Platform',          'Platformer',      430),
    ('0198d000-0000-7000-8000-000000000044', 'MMO',           'GENRE', 'MMO',               'MMO',             440),
    ('0198d000-0000-7000-8000-000000000045', 'MOBA',          'GENRE', 'MOBA',              'MOBA',            450),
    ('0198d000-0000-7000-8000-000000000046', 'BATTLE_ROYALE', 'GENRE', 'Battle royale',     'Battle royale',   460),
    ('0198d000-0000-7000-8000-000000000047', 'INDIE',         'GENRE', 'Bağımsız (indie)',  'Indie',           470);

-- 5) Raporlar (2026-12-20, Nisa onayı: Content entegrasyonu tamamlanırken aynı dosyaya eklendi; V200 hiçbir kalıcı veritabanına
--    uygulanmadan önce). Kullanıcı başkasının haberini (NEWS) ya da haber yorumunu (NEWS_COMMENT) bir kez raporlar; rapor
--    admin-service'e ContentReported olayıyla gider, karar ModerationActionTaken ile geri gelir. reporter_id ve
--    target_author_id başka servisin referansıdır (REF). Durum yalnız admin kararıyla değişir.
create table content_reports (
    id               uuid         not null,
    target_type      varchar(16)  not null,
    target_id        uuid         not null,
    content_id       uuid         not null,
    reporter_id      uuid         not null,
    target_author_id uuid         not null,
    reason           varchar(32)  not null,
    detail           varchar(500),
    status           varchar(16)  not null default 'OPEN',
    created_at       timestamptz  not null,
    updated_at       timestamptz  not null,
    version          bigint       not null default 0,
    constraint pk_content_reports primary key (id),
    constraint fk_content_reports_content foreign key (content_id) references contents (id) on delete cascade,
    constraint uq_content_reports_reporter_target unique (reporter_id, target_type, target_id),
    constraint ck_content_reports_target_type check (target_type in ('NEWS', 'NEWS_COMMENT')),
    constraint ck_content_reports_reason check (reason in ('SPAM', 'HARASSMENT', 'HATE_SPEECH', 'SEXUAL_CONTENT',
        'VIOLENCE', 'ILLEGAL_CONTENT', 'MISINFORMATION', 'OTHER')),
    constraint ck_content_reports_detail check (detail is null or char_length(btrim(detail)) between 1 and 500),
    constraint ck_content_reports_status check (status in ('OPEN', 'RESOLVED', 'DISMISSED'))
);

-- Saatlik rapor sınırı (kişi başına) ve karar sonrası hedefin raporlarının güncellenmesi.
create index ix_content_reports_reporter_created on content_reports (reporter_id, created_at);
create index ix_content_reports_target on content_reports (target_type, target_id);

-- 6) Haber yorumu moderasyon kararları (admin-service ModerationActionTaken, hedef NEWS_COMMENT): değişmez kayıt. Haberin
--    kendi kararları mevcut content_moderation_actions tablosundadır.
create table content_comment_moderation_actions (
    id         uuid         not null,
    comment_id uuid         not null,
    content_id uuid         not null,
    action     varchar(16)  not null,
    actor_id   uuid         not null,
    actor_role varchar(16)  not null,
    reason     varchar(500) not null,
    event_id   uuid,
    created_at timestamptz  not null,
    constraint pk_content_comment_moderation_actions primary key (id),
    constraint fk_content_comment_moderation_comment foreign key (comment_id) references content_comments (id)
        on delete cascade,
    constraint fk_content_comment_moderation_content foreign key (content_id) references contents (id) on delete cascade,
    constraint ck_content_comment_moderation_action check (action in ('REMOVE', 'RESTORE')),
    constraint ck_content_comment_moderation_role check (actor_role in ('MODERATOR', 'ADMIN')),
    constraint ck_content_comment_moderation_reason check (char_length(btrim(reason)) between 1 and 500)
);

create index ix_content_comment_moderation_comment on content_comment_moderation_actions (comment_id, created_at desc);
create index ix_content_comment_moderation_actor on content_comment_moderation_actions (actor_id);
