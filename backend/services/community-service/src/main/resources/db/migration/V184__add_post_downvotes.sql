-- COM-06 genişletmesi: gönderiye aşağı oy. Yeni tablo açılmaz; mevcut beğeni kaydı (post_likes) oyun yönünü taşır.
-- PK (post_id, user_id) değişmez: bir kullanıcının bir gönderide en çok BİR oyu vardır (yukarı ya da aşağı).
-- Mevcut tüm satırlar beğenidir (yukarı oy); varsayılan 'UP' bunları olduğu gibi korur.
-- posts.like_count yukarı oy sayısı olarak kalır (geriye dönük uyumlu); aşağı oylar ayrı sayaçta tutulur.
-- Popülerlik puanı (like_count + comment_count) değişmez.

alter table post_likes
    add column vote varchar(4) not null default 'UP';

alter table post_likes
    add constraint ck_post_likes_vote check (vote in ('UP', 'DOWN'));

alter table posts
    add column downvote_count integer not null default 0;

alter table posts
    add constraint ck_posts_downvote_count check (downvote_count >= 0);
