-- Verisi silinen hesap için sonradan gelen bilgilendirme isteklerinin kuyruğa yazılmasını engelleyen iz. Kişisel veri yoktur.
CREATE TABLE erased_accounts (
    user_id   uuid        NOT NULL,
    erased_at timestamptz NOT NULL,
    CONSTRAINT pk_erased_accounts PRIMARY KEY (user_id)
);
