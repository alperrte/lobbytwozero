-- CONT-16: Haber için kaynak yayım tarihi tek alandır. Eski kaynak tarihleri korunur; ilk tarih
-- (sort_order sırasıyla) haber alanına taşınır. Farklı eski tarihlerin tamamı source_date'de kalır.
alter table contents add column source_publication_date date;

update contents c
set source_publication_date = (
    select s.source_date
    from content_sources s
    where s.content_id = c.id and s.source_date is not null
    order by s.sort_order
    limit 1
)
where exists (
    select 1 from content_sources s where s.content_id = c.id and s.source_date is not null
);

-- Ad veya HTTPS bağlantısından biri yeterlidir. İkisi de boş olan satırlar uygulamada atılır.
alter table content_sources alter column title drop not null;
alter table content_sources drop constraint ck_content_sources_title;
alter table content_sources add constraint ck_content_sources_title
    check (title is null or char_length(btrim(title)) between 1 and 150);
alter table content_sources add constraint ck_content_sources_nonempty
    check (title is not null or url is not null);
