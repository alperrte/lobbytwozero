-- Güvenlik bildirimi kuyruğu (B12): bildirim, onu doğuran değişiklikle aynı işlemde yazılır ve teslim edilince silinir.
-- Alıcı adresi şifreli tutulur (AES-256-GCM, AAD = account_id). Tür için CHECK yoktur: yeni bildirim türü migration
-- gerektirmesin diye değer uygulamadaki enum ile sınırlıdır.
CREATE TABLE auth_notification_outbox (
    id                   uuid        NOT NULL,
    account_id           uuid        NOT NULL,
    idempotency_key      uuid        NOT NULL,
    notification_type    varchar(32) NOT NULL,
    recipient_ciphertext bytea       NOT NULL,
    recipient_nonce      bytea       NOT NULL,
    key_version          smallint    NOT NULL,
    request_locale       varchar(8),
    attempts             integer     NOT NULL DEFAULT 0,
    next_attempt_at      timestamptz NOT NULL,
    last_error           varchar(64),
    occurred_at          timestamptz NOT NULL,
    created_at           timestamptz NOT NULL,
    CONSTRAINT pk_auth_notification_outbox PRIMARY KEY (id),
    CONSTRAINT fk_auth_notification_outbox_account
        FOREIGN KEY (account_id) REFERENCES accounts (id) ON DELETE CASCADE,
    CONSTRAINT ck_auth_notification_outbox_attempts CHECK (attempts >= 0)
);

CREATE INDEX ix_auth_notification_outbox_due ON auth_notification_outbox (next_attempt_at);
CREATE INDEX ix_auth_notification_outbox_account_id ON auth_notification_outbox (account_id);
