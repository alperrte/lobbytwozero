-- Silinen hesapların izi: yalnız hesap kimliği ve silinme zamanı (kişisel veri yok).
-- Gecikmiş bir olay ya da süresi dolmamış bir access token, silinen hesabın profilini yeniden açamasın diye tutulur.
CREATE TABLE erased_accounts (
    user_id   uuid        NOT NULL,
    erased_at timestamptz NOT NULL,
    CONSTRAINT pk_erased_accounts PRIMARY KEY (user_id)
);
