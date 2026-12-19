-- COM-19 revizyonu: forum konularının başlığı.
-- posts.title (V181) şimdiye kadar yalnız türlü oyun içeriğinde (content_type) bulunabiliyordu. Forum konuları da aynı kolonu
-- kullanır; ayrı kolon açılmaz. Geriye dönük uyum: başlıksız açılmış mevcut forum konuları (title NULL) geçerli kalır;
-- yeni konularda başlık zorunluluğunu uygulama katmanı uygular. Forum dışı sıradan gönderiler yine başlık taşıyamaz,
-- türlü içerikte başlık yine zorunludur.

alter table posts drop constraint ck_posts_title;

alter table posts add constraint ck_posts_title
    check ((title is null and content_type is null)
        or (title is not null and char_length(btrim(title)) between 1 and 120
            and (content_type is not null or forum_id is not null)));

-- Forum konu listesindeki "son etkinlik": sayfadaki konuların en yeni görünür yorumu tek toplu sorguyla okunur.
create index ix_comments_post_visible_created_at on comments (post_id, created_at desc) where status = 'VISIBLE';
