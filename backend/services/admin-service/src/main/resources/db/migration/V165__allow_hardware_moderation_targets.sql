-- HW-13/HW-14: hardware-service donanım incelemesi ve indirim gönderisi raporları da moderasyon vakası olur.
ALTER TABLE moderation_cases DROP CONSTRAINT moderation_cases_source_service_check;
ALTER TABLE moderation_cases ADD CONSTRAINT moderation_cases_source_service_check
    CHECK (source_service IN ('community-service', 'hardware-service'));

ALTER TABLE moderation_cases DROP CONSTRAINT moderation_cases_target_type_check;
ALTER TABLE moderation_cases ADD CONSTRAINT moderation_cases_target_type_check
    CHECK (target_type IN ('POST', 'COMMENT', 'HARDWARE_REVIEW', 'DEAL_POST'));

-- ModerationDecisionApplied olayının rapor kimliği yoktur; rapor tekilliği (UNIQUE) korunur.
ALTER TABLE inbox_events ALTER COLUMN report_id DROP NOT NULL;
