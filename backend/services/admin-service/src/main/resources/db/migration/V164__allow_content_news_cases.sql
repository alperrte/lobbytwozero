-- Content haber ve haber yorumu raporları (2026-12-20, Nisa: Content entegrasyonu). Community vakaları, kararlar ve denetim
-- kayıtları aynen kalır; yalnız izin verilen değerler genişler ve vakaya isteğe bağlı bağlam kolonu eklenir.
alter table moderation_cases drop constraint moderation_cases_source_service_check;
alter table moderation_cases add constraint moderation_cases_source_service_check
    check (source_service in ('community-service', 'content-service'));

alter table moderation_cases drop constraint moderation_cases_target_type_check;
alter table moderation_cases add constraint moderation_cases_target_type_check
    check (target_type in ('POST', 'COMMENT', 'NEWS', 'NEWS_COMMENT'));

-- Kaynak ve hedef türü birbirine uymalı: Community gönderi/yorum, Content haber/haber yorumu.
alter table moderation_cases add constraint ck_moderation_cases_source_target
    check ((source_service = 'community-service' and target_type in ('POST', 'COMMENT'))
        or (source_service = 'content-service' and target_type in ('NEWS', 'NEWS_COMMENT')));

-- Haber yorumu vakasında yorumun ait olduğu haber (content-service REF; FK değil). Diğer vakalarda null.
alter table moderation_cases add column context_id uuid;
