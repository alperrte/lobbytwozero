-- Sohbet sabitleme (kisiye ozel) ve mesaj sabitleme (sohbetteki herkese ortak).

-- Uyenin kendi sohbet listesinde basa sabitledigi sohbet. Sinir (en fazla 3) uygulamada denetlenir.
alter table conversation_members
    add column pinned_at timestamptz;

create index ix_conversation_members_user_pinned
    on conversation_members (user_id)
    where pinned_at is not null and left_at is null;

-- Sabitlenen mesaj. pinned_by baska servise (auth/user) aittir: REF, FK yok.
alter table messages
    add column pinned_at timestamptz,
    add column pinned_by uuid,
    add constraint ck_messages_pinned_by check ((pinned_at is null) = (pinned_by is null)),
    -- Herkesten silinen mesaj sabit kalamaz.
    add constraint ck_messages_pinned_live check (deleted_at is null or pinned_at is null);

create index ix_messages_pinned on messages (conversation_id, pinned_at)
    where pinned_at is not null;
