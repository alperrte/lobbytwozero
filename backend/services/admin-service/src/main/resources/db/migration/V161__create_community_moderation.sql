create table moderation_cases (
    id uuid primary key,
    source_service varchar(32) not null check (source_service = 'community-service'),
    target_type varchar(16) not null check (target_type = 'POST'),
    target_id uuid not null,
    target_author_id uuid not null,
    report_count integer not null default 1 check (report_count > 0),
    status varchar(16) not null default 'OPEN' check (status in ('OPEN', 'RESOLVED')),
    created_at timestamptz not null,
    version bigint not null default 0,
    unique (source_service, target_type, target_id)
);

create table inbox_events (
    event_id uuid primary key,
    event_type varchar(64) not null,
    producer varchar(32) not null,
    report_id uuid not null unique,
    processed_at timestamptz not null default now()
);

create table moderation_actions (
    id uuid primary key,
    case_id uuid not null references moderation_cases(id),
    actor_id uuid not null,
    action varchar(16) not null check (action in ('HIDE', 'RESTORE')),
    reason varchar(500) not null check (length(trim(reason)) > 0),
    apply_status varchar(16) not null default 'PENDING_APPLY'
        check (apply_status in ('PENDING_APPLY', 'APPLIED')),
    next_attempt_at timestamptz not null,
    created_at timestamptz not null,
    version bigint not null default 0
);
create unique index ux_moderation_pending_case on moderation_actions(case_id) where apply_status = 'PENDING_APPLY';
create index ix_moderation_decision_due on moderation_actions(next_attempt_at) where apply_status = 'PENDING_APPLY';

create table audit_logs (
    id uuid primary key,
    actor_id uuid not null,
    actor_role varchar(16) not null check (actor_role in ('ADMIN', 'MODERATOR')),
    action varchar(16) not null,
    target_type varchar(16) not null,
    target_id uuid not null,
    reason varchar(500) not null,
    metadata jsonb not null default '{}',
    request_id uuid not null unique,
    created_at timestamptz not null
);

create function prevent_admin_audit_mutation() returns trigger language plpgsql as $$
begin
    raise exception 'Admin audit is append-only';
end;
$$;

create trigger admin_audit_immutable before update or delete or truncate on audit_logs
for each statement execute function prevent_admin_audit_mutation();
