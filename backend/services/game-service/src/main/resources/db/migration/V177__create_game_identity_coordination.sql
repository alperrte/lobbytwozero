-- GAME-26: dış kimlik taşıma/ayırma (REASSIGN/SPLIT) koordinatörünün kalıcı kaydı.
--
-- game_identity_operations: operasyonun değişmez gövdesi, kalıcı karar ve kurtarma kiralaması. Karar (COMMITTED/ABORTED) bir kez
-- yazılır; terminal kayıtlar silinmez (tombstone/idempotency). Aktif engelin sahibi PREPARING satırıdır: yerel yazıcılar bu satırı
-- görürse (aynı transaction'da, oyun advisory kilidi altında) yeni referans yazmaz.
-- game_identity_operation_participants: her katılımcı için hazırlama sonucu ve kalıcı teslim (finalize) durumu.
-- Katılımcı servis adları Game yapılandırmasından gelir; kayıt, operasyon başladığı andaki listeyi dondurur.

create table game_identity_operations (
    operation_id        uuid         primary key,
    idempotency_key     varchar(128) not null,
    request_fingerprint char(64)     not null,
    kind                varchar(16)  not null,
    provider            varchar(32)  not null,
    external_id         varchar(128) not null,
    source_game_id      uuid         not null,
    target_game_id      uuid         not null,
    actor_id            uuid         not null,
    evidence            varchar(1000) not null,
    state               varchar(16)  not null,
    abort_reason        varchar(64),
    decision_version    integer,
    decided_at          timestamptz,
    lease_owner         varchar(64),
    lease_until         timestamptz,
    fence               bigint       not null default 0,
    created_at          timestamptz  not null default now(),
    updated_at          timestamptz  not null default now(),
    version             bigint       not null default 0,
    constraint uq_game_identity_operations_key unique (idempotency_key),
    constraint ck_game_identity_operations_kind check (kind in ('REASSIGN', 'SPLIT')),
    constraint ck_game_identity_operations_state check (state in ('PREPARING', 'COMMITTED', 'ABORTED')),
    constraint ck_game_identity_operations_games check (source_game_id <> target_game_id),
    constraint ck_game_identity_operations_decision check (
        (state = 'PREPARING' and decision_version is null and decided_at is null and abort_reason is null)
        or (state = 'COMMITTED' and decision_version >= 1 and decided_at is not null and abort_reason is null)
        or (state = 'ABORTED' and decision_version >= 1 and decided_at is not null and abort_reason is not null)),
    constraint ck_game_identity_operations_evidence check (char_length(btrim(evidence)) between 8 and 1000)
);

-- Aynı dış kimlik için aynı anda yalnız bir açık operasyon; oyun çakışmaları ayrıca advisory kilit altında denetlenir.
create unique index uq_game_identity_operations_open_reference on game_identity_operations (provider, external_id)
    where state = 'PREPARING';
create index ix_game_identity_operations_open_source on game_identity_operations (source_game_id) where state = 'PREPARING';
create index ix_game_identity_operations_open_target on game_identity_operations (target_game_id) where state = 'PREPARING';
create index ix_game_identity_operations_stale on game_identity_operations (updated_at) where state = 'PREPARING';

create table game_identity_operation_participants (
    operation_id      uuid         not null references game_identity_operations (operation_id) on delete restrict,
    participant       varchar(64)  not null,
    prepare_state     varchar(16)  not null default 'PENDING',
    prepare_error     varchar(64),
    finalize_state    varchar(16)  not null default 'PENDING',
    finalize_attempts integer      not null default 0,
    next_attempt_at   timestamptz,
    last_error        varchar(64),
    updated_at        timestamptz  not null default now(),
    primary key (operation_id, participant),
    constraint ck_game_identity_participants_name check (participant ~ '^[a-z][a-z0-9-]{0,63}$'),
    constraint ck_game_identity_participants_prepare check (prepare_state in ('PENDING', 'PREPARED', 'REJECTED', 'FAILED')),
    constraint ck_game_identity_participants_finalize check (finalize_state in ('PENDING', 'ACKED')),
    constraint ck_game_identity_participants_attempts check (finalize_attempts >= 0)
);

create index ix_game_identity_participants_undelivered on game_identity_operation_participants (next_attempt_at)
    where finalize_state = 'PENDING';
