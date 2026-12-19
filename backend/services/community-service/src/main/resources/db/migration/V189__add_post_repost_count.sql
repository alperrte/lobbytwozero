-- Akış sıralaması: "en fazla beğeni alan" (like_count = yukarı oy) ve "en fazla yeniden paylaşılan" (repost_count).
-- repost_count, orijinal gönderinin GÖRÜNÜR (status = 'VISIBLE') repost sayısıdır. Repost oluşturma, yazarın silmesi,
-- moderasyonla gizleme/geri açma/kaldırma ve hesap silme (ham SQL) aynı satırın status kolonunu değiştirdiği için sayaç
-- tek yerde, aynı transaction içinde trigger ile tutulur (docs/database.md: sayaç aynı transaction'da güncellenir).
-- Trigger yalnız repost satırlarında ve status gerçekten değişince çalışır; orijinalin version ve updated_at kolonları
-- değişmez (yalnız sayaç). Entity bu kolonu yazmaz (insertable/updatable = false).

alter table posts add column repost_count integer not null default 0;
alter table posts add constraint ck_posts_repost_count check (repost_count >= 0);

update posts p
set repost_count = r.total
from (select repost_of_id, count(*) as total
      from posts
      where repost_of_id is not null and status = 'VISIBLE'
      group by repost_of_id) r
where p.id = r.repost_of_id;

create function posts_maintain_repost_count() returns trigger
    language plpgsql
as
$$
declare
    delta integer := 0;
    original uuid;
begin
    if tg_op = 'INSERT' then
        original := new.repost_of_id;
        delta := case when new.status = 'VISIBLE' then 1 else 0 end;
    elsif tg_op = 'DELETE' then
        original := old.repost_of_id;
        delta := case when old.status = 'VISIBLE' then -1 else 0 end;
    else
        original := new.repost_of_id;
        delta := (case when new.status = 'VISIBLE' then 1 else 0 end)
               - (case when old.status = 'VISIBLE' then 1 else 0 end);
    end if;
    if original is not null and delta <> 0 then
        update posts set repost_count = greatest(repost_count + delta, 0) where id = original;
    end if;
    return null;
end;
$$;

create trigger trg_posts_repost_count_insert
    after insert on posts
    for each row
    when (new.repost_of_id is not null)
execute function posts_maintain_repost_count();

create trigger trg_posts_repost_count_update
    after update of status on posts
    for each row
    when (new.repost_of_id is not null and old.status is distinct from new.status)
execute function posts_maintain_repost_count();

create trigger trg_posts_repost_count_delete
    after delete on posts
    for each row
    when (old.repost_of_id is not null)
execute function posts_maintain_repost_count();

-- Sıralama indeksleri: mevcut ix_posts_visible_popularity ile aynı biçim (kısmi, yalnız VISIBLE).
create index ix_posts_visible_like_count on posts (like_count desc, created_at desc, id desc) where status = 'VISIBLE';
create index ix_posts_visible_repost_count on posts (repost_count desc, created_at desc, id desc) where status = 'VISIBLE';
