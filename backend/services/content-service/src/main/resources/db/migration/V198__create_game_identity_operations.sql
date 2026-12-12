-- GAME-26 (V198: Content aralığı V101–V110 doluya yakın, V110 ertelenmiş bildirime ayrılı; numara kullanıcı onayıyla ayrıldı, bkz. docs/decisions/migrations.md): oyun dış kimliği taşıma/ayırma koordinasyonunda katılımcı kaydı (Game koordinatör, Content katılımcı).
-- Satır hem idempotency kaydı hem terminal mezar taşıdır (otomatik silinmez). state=PREPARED olan satır, kaynak ve hedef oyun
-- için yeni içerik-oyun ilişkisi yazımını engeller; engel yalnız Game'in kesin kararıyla (COMMITTED/ABORTED) kalkar.
-- Kişisel veri tutulmaz: yalnız oyun kimlikleri ve toplam referans sayıları.
CREATE TABLE game_identity_operations (
    operation_id uuid CONSTRAINT pk_game_identity_operations PRIMARY KEY,
    kind varchar(16) NOT NULL,
    source_game_id uuid NOT NULL,
    target_game_id uuid NOT NULL,
    state varchar(16) NOT NULL,
    reject_reason varchar(48),
    decision_version integer,
    source_references bigint NOT NULL DEFAULT 0,
    target_references bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    updated_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT ck_game_identity_operations_kind CHECK (kind IN ('REASSIGN', 'SPLIT')),
    CONSTRAINT ck_game_identity_operations_state CHECK (state IN ('PREPARED', 'REJECTED', 'COMMITTED', 'ABORTED')),
    CONSTRAINT ck_game_identity_operations_games CHECK (source_game_id <> target_game_id),
    CONSTRAINT ck_game_identity_operations_counts CHECK (source_references >= 0 AND target_references >= 0),
    CONSTRAINT ck_game_identity_operations_reject CHECK (reject_reason IS NULL
        OR reject_reason IN ('GAME_REFERENCES_EXIST', 'GAME_IDENTITY_OPERATION_IN_PROGRESS')),
    CONSTRAINT ck_game_identity_operations_decision CHECK (
        (state IN ('COMMITTED', 'ABORTED') AND decision_version >= 1) OR (state IN ('PREPARED', 'REJECTED') AND decision_version IS NULL))
);

-- Yazma engeli sorgusu yalnız açık (PREPARED) operasyonlara bakar.
CREATE INDEX ix_game_identity_operations_open_source ON game_identity_operations (source_game_id) WHERE state = 'PREPARED';
CREATE INDEX ix_game_identity_operations_open_target ON game_identity_operations (target_game_id) WHERE state = 'PREPARED';
-- Game kararını sorgulayan kurtarma işçisi için.
CREATE INDEX ix_game_identity_operations_open_age ON game_identity_operations (updated_at) WHERE state = 'PREPARED';

-- Referans sayımı oyun bazındadır ve taslak, yayımlanmış, kaldırılmış, arşivlenmiş ve soft-delete içeriği kapsar.
create index if not exists ix_contents_game_id_all on contents (game_id) where game_id is not null;
