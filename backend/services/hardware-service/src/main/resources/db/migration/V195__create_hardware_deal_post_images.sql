-- Kampanya gönderisi görseli (HW V2 §F): gönderi başına en fazla BİR isteğe bağlı görsel.
-- Bayt içeriği medya servisi olmadan sahibi servisin DB'sinde tutulur (SECURITY.md §13). İçerik sunucuda yeniden kodlanmıştır
-- (EXIF/gömülü veri atılmış); yalnız JPEG/PNG kabul edilir. Mevcut gönderiler görselsiz kalır (geriye dönük uyumlu).

CREATE TABLE hardware_deal_post_images (
    post_id uuid CONSTRAINT pk_hardware_deal_post_images PRIMARY KEY
        CONSTRAINT fk_hardware_deal_post_images_post REFERENCES hardware_deal_posts(id) ON DELETE CASCADE,
    mime_type varchar(16) NOT NULL,
    width integer NOT NULL,
    height integer NOT NULL,
    size_bytes integer NOT NULL,
    content bytea NOT NULL,
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT ck_hardware_deal_post_images_mime CHECK (mime_type IN ('image/jpeg','image/png')),
    CONSTRAINT ck_hardware_deal_post_images_dimensions CHECK (width BETWEEN 1 AND 6000 AND height BETWEEN 1 AND 6000
        AND width::bigint * height <= 12000000),
    CONSTRAINT ck_hardware_deal_post_images_size CHECK (size_bytes BETWEEN 1 AND 2097152
        AND size_bytes = octet_length(content)),
    CONSTRAINT ck_hardware_deal_post_images_version CHECK (version >= 0)
);

-- Görsel işlemleri append-only denetim kaydına yazılır: izin verilen eylem listesi genişletilir.
ALTER TABLE hardware_deal_audit DROP CONSTRAINT ck_hardware_deal_audit_action;
ALTER TABLE hardware_deal_audit ADD CONSTRAINT ck_hardware_deal_audit_action CHECK (action IN
    ('CREATE_POST','UPDATE_POST','DELETE_POST','CREATE_COMMENT','DELETE_COMMENT',
     'VOTE_POST','UNVOTE_POST','REPORT_POST','REPORT_COMMENT','PUT_POST_IMAGE','DELETE_POST_IMAGE'));
