-- PERF-13/22 / PWEB-06: oyuncu deneyimi paylaşımı. Mevcut özel oturum/rapor kayıtlarından ayrıdır:
-- yalnız kullanıcının açık onayıyla yayımlanan kayıtlar burada yaşar, hiçbir özel kayıt otomatik taşınmaz.
-- user_id, game_id ve hardware_profile_id başka servislere ait mantıksal REF'tir (FK yok). Donanım özeti
-- YAYIN ANINDAKİ ürün/model/RAM bilgisinin kopyasıdır; sonraki donanım değişimi eski deneyimi etkilemez.
-- user_id ve hardware_profile_id hiçbir herkese açık yanıtta dönmez.

CREATE TABLE performance_experiences (
    id uuid CONSTRAINT pk_performance_experiences PRIMARY KEY,
    user_id uuid NOT NULL,
    client_request_id uuid NOT NULL,
    game_id uuid NOT NULL,
    game_title varchar(200) NOT NULL,
    hardware_profile_id uuid NOT NULL,
    cpu_product_id uuid,
    cpu_name varchar(200),
    gpu_product_id uuid,
    gpu_name varchar(200),
    ram_gb integer,
    resolution varchar(16) NOT NULL,
    graphics_preset varchar(16) NOT NULL,
    avg_fps double precision NOT NULL,
    note varchar(500),
    status varchar(16) NOT NULL,
    consented_at timestamptz NOT NULL,
    published_at timestamptz,
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT uq_performance_experiences_request UNIQUE (user_id, client_request_id),
    CONSTRAINT ck_performance_experiences_status CHECK (
        (status = 'PUBLISHED' AND published_at IS NOT NULL) OR (status = 'UNPUBLISHED' AND published_at IS NULL)),
    CONSTRAINT ck_performance_experiences_title CHECK (length(btrim(game_title)) > 0),
    CONSTRAINT ck_performance_experiences_resolution CHECK (resolution ~ '^[0-9]{3,5}x[0-9]{3,5}$'),
    CONSTRAINT ck_performance_experiences_preset CHECK (graphics_preset IN ('LOW', 'MEDIUM', 'HIGH', 'ULTRA', 'CUSTOM')),
    CONSTRAINT ck_performance_experiences_fps CHECK (avg_fps > 0 AND avg_fps <= 1000),
    CONSTRAINT ck_performance_experiences_ram CHECK (ram_gb IS NULL OR (ram_gb > 0 AND ram_gb <= 4096)),
    CONSTRAINT ck_performance_experiences_hardware CHECK (
        cpu_name IS NOT NULL OR gpu_name IS NOT NULL OR ram_gb IS NOT NULL),
    CONSTRAINT ck_performance_experiences_version CHECK (version >= 0)
);

CREATE INDEX ix_performance_experiences_discovery ON performance_experiences(game_id, published_at DESC, id)
    WHERE status = 'PUBLISHED';
CREATE INDEX ix_performance_experiences_gpu ON performance_experiences(game_id, gpu_product_id)
    WHERE status = 'PUBLISHED' AND gpu_product_id IS NOT NULL;
CREATE INDEX ix_performance_experiences_user ON performance_experiences(user_id, created_at DESC);

-- Auth D4 hesap silme: V22 fonksiyonuna paylaşılan deneyim temizliği eklenir (hesap başına en çok 200 kayıt).
CREATE OR REPLACE FUNCTION erase_performance_account(account_id uuid) RETURNS boolean LANGUAGE plpgsql AS $$
BEGIN
    DELETE FROM performance_experiences WHERE user_id=account_id;
    DELETE FROM performance_sessions WHERE id IN (
        SELECT id FROM performance_sessions WHERE user_id=account_id ORDER BY id LIMIT 1000);
    DELETE FROM sync_batches WHERE id IN (
        SELECT id FROM sync_batches WHERE user_id=account_id ORDER BY id LIMIT 1000);
    DELETE FROM device_links d WHERE d.user_id=account_id
        AND NOT EXISTS (SELECT 1 FROM sync_batches b WHERE b.device_link_id=d.id)
        AND NOT EXISTS (SELECT 1 FROM performance_sessions s WHERE s.device_link_id=d.id);
    DELETE FROM sync_consents WHERE user_id=account_id;
    DELETE FROM performance_write_limits WHERE bucket_key IN (
            'sync-user:'||account_id, 'link-user:'||account_id, 'session-user:'||account_id)
        OR bucket_key LIKE 'sync-device:'||account_id||':%';
    RETURN NOT (
        EXISTS(SELECT 1 FROM performance_experiences WHERE user_id=account_id)
        OR EXISTS(SELECT 1 FROM performance_sessions WHERE user_id=account_id)
        OR EXISTS(SELECT 1 FROM sync_batches WHERE user_id=account_id)
        OR EXISTS(SELECT 1 FROM device_links WHERE user_id=account_id)
        OR EXISTS(SELECT 1 FROM sync_consents WHERE user_id=account_id));
END;
$$;
