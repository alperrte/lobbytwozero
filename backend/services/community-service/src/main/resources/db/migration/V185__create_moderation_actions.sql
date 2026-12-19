-- COM-16/COM-17/COM-19: ortak yönetim panelinden yapılan topluluk moderasyonunun değiştirilemez denetim kaydı
-- (SECURITY.md: moderatör/yönetici işlemleri gerekçeli ve audit'lidir; kayıt append-only'dir).
-- actor_id: işlemi yapan moderatör/yönetici hesabı (auth REF, FK yok). Hesap silinirse kimlik "silinmiş hesap" kimliğine
-- çevrilir; satır silinmez. target_id: gönderi, yorum ya da forum kimliği (polimorfik, FK yok; içerik silinse de kayıt kalır).

create table community_moderation_actions (
    id          uuid         not null,
    actor_id    uuid         not null,
    target_type varchar(16)  not null,
    target_id   uuid         not null,
    action      varchar(16)  not null,
    reason      varchar(500) not null,
    created_at  timestamptz  not null,
    constraint pk_community_moderation_actions primary key (id),
    constraint ck_community_moderation_actions_target check (target_type in ('POST', 'COMMENT', 'FORUM')),
    constraint ck_community_moderation_actions_action check (action in ('HIDE', 'RESTORE', 'REMOVE', 'DISMISS')),
    constraint ck_community_moderation_actions_reason check (char_length(btrim(reason)) between 1 and 500)
);

-- İçeriğin moderasyon geçmişi (yeniden eskiye).
create index ix_community_moderation_actions_target
    on community_moderation_actions (target_type, target_id, created_at desc);
