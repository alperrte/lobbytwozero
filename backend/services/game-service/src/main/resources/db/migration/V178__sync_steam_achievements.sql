alter table game_achievement_definitions
    add column provider varchar(32),
    add column external_id varchar(128),
    add column icon_url varchar(512),
    add column locked_icon_url varchar(512),
    add column hidden boolean not null default false,
    add column title_tr varchar(120),
    add column description_tr varchar(2000),
    add column global_percent double precision check (global_percent between 0 and 100),
    add constraint uq_game_achievement_provider unique (game_id, provider, external_id),
    add constraint ck_game_achievement_provider check ((provider is null) = (external_id is null));

create table game_achievement_sync (
    game_id uuid primary key references games(id) on delete cascade,
    external_id varchar(128) not null,
    outcome varchar(16) not null check (outcome in ('PENDING','AVAILABLE','EMPTY','UNAVAILABLE')),
    last_success_at timestamptz,
    next_attempt_at timestamptz not null,
    failures integer not null default 0 check (failures between 0 and 12),
    lease uuid
);
create index ix_game_achievement_sync_due on game_achievement_sync(next_attempt_at);
