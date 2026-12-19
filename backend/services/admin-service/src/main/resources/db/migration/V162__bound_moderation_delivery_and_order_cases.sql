-- Teslimat denemeleri sınırlıdır: sınırı aşan karar FAILED olur ve kısmi benzersiz dizinden çıkar,
-- böylece aynı vaka için yeni karar verilebilir.
alter table moderation_actions drop constraint moderation_actions_apply_status_check;
alter table moderation_actions add constraint moderation_actions_apply_status_check
    check (apply_status in ('PENDING_APPLY', 'APPLIED', 'FAILED'));

-- Vaka listesi son rapora göre sıralanır; eski vakaya gelen yeni rapor listeyi öne taşır.
alter table moderation_cases add column last_reported_at timestamptz;
update moderation_cases set last_reported_at = created_at;
alter table moderation_cases alter column last_reported_at set not null;
create index ix_moderation_cases_last_reported on moderation_cases(last_reported_at desc, id);
