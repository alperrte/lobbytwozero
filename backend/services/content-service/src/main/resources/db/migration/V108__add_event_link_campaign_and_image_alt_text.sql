-- Etkinlik bağlantısı (EVT-22, content ayağı), kampanya geçerliliği (FR-CONT-02), görsel alt metni (CONT-14/15), yönetim
-- listesi indeksi ve anonimleştirilmiş resmî duyurular için mükerrer indeksinin daraltılması. Veri silinmez.

-- event_id: event-service'teki etkinliğe REF (FK yok; bağlanırken event-service'te doğrulanır). Yalnız resmî duyuru
-- bağlanabilir. campaign_*: yalnız kampanya içeriğinde dolu; bitiş zorunlu, başlangıç isteğe bağlıdır. Durum (yakında /
-- geçerli / süresi doldu) saklanmaz, okuma anında hesaplanır.
alter table contents
    add column event_id           uuid,
    add column campaign_starts_at timestamptz,
    add column campaign_ends_at   timestamptz;

alter table contents
    add constraint ck_contents_event_link check (event_id is null or type = 'ANNOUNCEMENT'),
    add constraint ck_contents_campaign check (
        campaign_starts_at is null or (campaign_ends_at is not null and campaign_starts_at < campaign_ends_at));

create index ix_contents_event_id on contents (event_id, published_at desc)
    where event_id is not null and status = 'PUBLISHED' and deleted_at is null;

create index ix_contents_campaign_ends_at on contents (campaign_ends_at, campaign_starts_at)
    where campaign_ends_at is not null and status = 'PUBLISHED' and deleted_at is null;

-- Yöneticinin resmî duyuru listesi (taslaklar dahil), oluşturulma zamanına göre.
create index ix_contents_type_created_at on contents (type, created_at desc, id desc)
    where deleted_at is null;

-- Hesabı silinen yöneticinin saklanan duyurularında yazar nil UUID olur (ayar kapalıyken hiç oluşmaz). İki ayrı
-- yöneticinin aynı metinli duyurusu anonimleşince silme işlemi tekil indekse takılmasın diye nil yazar indeks dışıdır.
drop index uq_contents_author_id_type_content_hash;
create unique index uq_contents_author_id_type_content_hash
    on contents (author_id, type, content_hash)
    where deleted_at is null and author_id <> '00000000-0000-0000-0000-000000000000';

-- Kampanya kategorisi: yalnız kampanya ucuyla atanır ve kaldırılır.
insert into content_categories (id, code, kind, name_tr, name_en, sort_order) values
    ('0198d000-0000-7000-8000-000000000019', 'CAMPAIGN', 'TOPIC', 'Kampanya', 'Campaign', 190);

alter table content_images
    add column alt_tr varchar(300),
    add column alt_en varchar(300);

alter table content_images
    add constraint ck_content_images_alt_text check (
        (alt_tr is null or char_length(btrim(alt_tr)) between 1 and 300)
        and (alt_en is null or char_length(btrim(alt_en)) between 1 and 300));
