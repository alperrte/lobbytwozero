-- GAME-26: oyun dış kimliği taşıma/ayırma koordinasyonunda katılımcı kaydı (Game koordinatör, Performance katılımcı).
-- Hamza kararı (2026-12-12; Alper onayı BEKLİYOR, onaylanana kadar DEV'e dağıtılmamalı): Performance oyuna bağlı kayıtlarını (performance_sessions.game_id, performance_experiences.game_id)
-- SAYMAZ ve işlemi bu nedenle REDDETMEZ; yazma engeli de koymaz. Bu tablo yalnız protokol kaydıdır: idempotent hazırlama, karar
-- ve terminal mezar taşı (geç gelen hazırlama iptal edilmiş operasyonu yeniden açamaz). Satırlar otomatik silinmez.
-- Kişisel veri tutulmaz: yalnız operasyon ve oyun kimlikleri.
CREATE TABLE game_identity_operations (
    operation_id uuid CONSTRAINT pk_game_identity_operations PRIMARY KEY,
    kind varchar(16) NOT NULL,
    source_game_id uuid NOT NULL,
    target_game_id uuid NOT NULL,
    state varchar(16) NOT NULL,
    decision_version integer,
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    updated_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT ck_game_identity_operations_kind CHECK (kind IN ('REASSIGN', 'SPLIT')),
    CONSTRAINT ck_game_identity_operations_state CHECK (state IN ('PREPARED', 'COMMITTED', 'ABORTED')),
    CONSTRAINT ck_game_identity_operations_games CHECK (source_game_id <> target_game_id),
    CONSTRAINT ck_game_identity_operations_decision CHECK (
        (state IN ('COMMITTED', 'ABORTED') AND decision_version >= 1) OR (state = 'PREPARED' AND decision_version IS NULL))
);
