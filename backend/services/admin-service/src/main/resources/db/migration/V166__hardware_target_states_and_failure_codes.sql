-- HW-13/HW-14 revizyonu: hardware hedefinin bilinen son görünürlük kararı. Vaka henüz yokken gelen
-- ModerationDecisionApplied olayı burada saklanır; rapor vakayı açtığında bu karar vakaya uygulanır.
-- Olaylar farklı sırada ulaşırsa decided_at'i daha yeni olan karar geçerli olur (son karar kazanır).
create table moderation_target_states (
    id uuid primary key,
    source_service varchar(32) not null check (source_service = 'hardware-service'),
    target_type varchar(16) not null check (target_type in ('HARDWARE_REVIEW', 'DEAL_POST')),
    target_id uuid not null,
    action varchar(16) not null check (action in ('HIDE', 'RESTORE')),
    decided_at timestamptz not null,
    updated_at timestamptz not null default now(),
    version bigint not null default 0,
    unique (source_service, target_type, target_id)
);

-- Teslim edilemeyen kararın nedeni. ATTEMPTS_EXHAUSTED: geçici hatalarla deneme hakkı bitti;
-- HARDWARE_PRODUCT_INACTIVE: ürün pasif olduğu için inceleme geri yüklenemez (kalıcı iş kuralı);
-- TARGET_REJECTED: hedef servis kararı kalıcı olarak reddetti. Mevcut FAILED satırları NULL kalır.
alter table moderation_actions add column failure_code varchar(32);
alter table moderation_actions add constraint moderation_actions_failure_code_check
    check (failure_code is null or (apply_status = 'FAILED'
        and failure_code in ('ATTEMPTS_EXHAUSTED', 'HARDWARE_PRODUCT_INACTIVE', 'TARGET_REJECTED')));
