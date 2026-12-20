-- Forum takibi (Community revizyonu, 2026-12-18): kullanıcının takip ettiği oyun forumları.
-- Takip, arkadaşlık/sosyal ilişkiden bağımsızdır ve yalnız Community'ye aittir. user_id auth-service'e ait mantıksal
-- referanstır (REF, FK yok). Bir kullanıcı bir forumu en çok bir kez takip eder (bileşik PK; eşzamanlı istekler
-- "on conflict do nothing" ile mükerrer satır üretmez). Forum fiziksel silinmez (RESTRICT); gizlenen forumun takip
-- satırları korunur, forum yeniden açılınca takip geri gelir. Hesap silmede kullanıcının satırları silinir.

create table forum_follows (
    forum_id   uuid        not null,
    user_id    uuid        not null,
    created_at timestamptz not null,
    constraint pk_forum_follows primary key (forum_id, user_id),
    constraint fk_forum_follows_forum foreign key (forum_id) references forums (id) on delete restrict
);

-- Kullanıcının takip ettiği forumlar (en yeni takip önce, keyset) ve "takip ettiklerim" akışındaki EXISTS alt sorgusu.
create index ix_forum_follows_user_created_at on forum_follows (user_id, created_at desc, forum_id desc);
