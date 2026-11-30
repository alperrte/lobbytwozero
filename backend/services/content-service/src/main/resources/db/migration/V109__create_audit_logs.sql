-- NFR-SEC-06 / FR-ADM-07 (docs/database.md §2.4): yöneticinin content-service'te yaptığı işlemlerin denetim kaydı.
-- Metin ya da kişisel veri tutulmaz: yalnız aktör ve hedef kimliği, işlem, içerik türü ve zaman. target_id'ye FK yoktur;
-- içerik kalıcı silinse de kayıt kalır. Moderasyon kararları ayrıca content_moderation_actions'tadır.
create table audit_logs (
    id          uuid        not null,
    actor_id    uuid        not null,
    actor_role  varchar(32) not null,
    action      varchar(48) not null,
    target_type varchar(32) not null,
    target_id   uuid        not null,
    reason      varchar(500),
    metadata    jsonb,
    request_id  varchar(64),
    created_at  timestamptz not null,
    constraint pk_audit_logs primary key (id),
    constraint ck_audit_logs_actor_role check (actor_role = 'ADMIN'),
    constraint ck_audit_logs_action check (action in (
        'CREATE', 'UPDATE', 'DELETE', 'PUBLISH', 'FEATURE', 'UNFEATURE', 'TRANSLATION_PUT', 'TRANSLATION_DELETE',
        'CATEGORIES_REPLACE', 'SOURCES_REPLACE', 'GAME_LINK', 'GAME_UNLINK', 'EVENT_LINK', 'EVENT_UNLINK',
        'CAMPAIGN_SET', 'CAMPAIGN_REMOVE', 'IMAGE_ADD', 'IMAGE_DELETE')),
    constraint ck_audit_logs_target_type check (target_type = 'CONTENT')
);

create index ix_audit_logs_target on audit_logs (target_id, created_at desc);
create index ix_audit_logs_actor on audit_logs (actor_id);

-- Append-only: silme, boşaltma ve güncelleme veritabanında reddedilir. Tek istisna hesap silmedir: aktör kimliği nil
-- UUID yapılabilir, satırın başka hiçbir alanı değişemez.
create function audit_logs_append_only() returns trigger
    language plpgsql
as
$$
begin
    if tg_op = 'UPDATE' then
        if new.actor_id = '00000000-0000-0000-0000-000000000000'
            and row (new.id, new.actor_role, new.action, new.target_type, new.target_id, new.reason, new.metadata,
                     new.request_id, new.created_at)
                is not distinct from
                row (old.id, old.actor_role, old.action, old.target_type, old.target_id, old.reason, old.metadata,
                     old.request_id, old.created_at) then
            return new;
        end if;
    end if;
    raise exception 'audit_logs is append-only';
end;
$$;

create trigger trg_audit_logs_no_update_delete
    before update or delete on audit_logs
    for each row execute function audit_logs_append_only();

create trigger trg_audit_logs_no_truncate
    before truncate on audit_logs
    for each statement execute function audit_logs_append_only();
