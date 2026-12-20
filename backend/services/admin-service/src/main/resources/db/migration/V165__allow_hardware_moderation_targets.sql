-- HW-13/HW-14: hardware-service donanım incelemesi ve indirim gönderisi raporları da moderasyon vakası olur.
-- V164'teki Community ve Content değerleri ile kaynak-hedef eşleşmeleri aynen korunur; yalnız hardware eklenir.
ALTER TABLE moderation_cases DROP CONSTRAINT moderation_cases_source_service_check;
ALTER TABLE moderation_cases ADD CONSTRAINT moderation_cases_source_service_check
    CHECK (source_service IN ('community-service', 'content-service', 'hardware-service'));

ALTER TABLE moderation_cases DROP CONSTRAINT moderation_cases_target_type_check;
ALTER TABLE moderation_cases ADD CONSTRAINT moderation_cases_target_type_check
    CHECK (target_type IN ('POST', 'COMMENT', 'NEWS', 'NEWS_COMMENT', 'HARDWARE_REVIEW', 'DEAL_POST'));

-- Kaynak ve hedef türü birbirine uymalı: Community gönderi/yorum, Content haber/haber yorumu,
-- Hardware donanım incelemesi/indirim gönderisi.
ALTER TABLE moderation_cases DROP CONSTRAINT ck_moderation_cases_source_target;
ALTER TABLE moderation_cases ADD CONSTRAINT ck_moderation_cases_source_target
    CHECK ((source_service = 'community-service' AND target_type IN ('POST', 'COMMENT'))
        OR (source_service = 'content-service' AND target_type IN ('NEWS', 'NEWS_COMMENT'))
        OR (source_service = 'hardware-service' AND target_type IN ('HARDWARE_REVIEW', 'DEAL_POST')));

-- ModerationDecisionApplied olayının rapor kimliği yoktur; rapor tekilliği (UNIQUE) korunur.
ALTER TABLE inbox_events ALTER COLUMN report_id DROP NOT NULL;
