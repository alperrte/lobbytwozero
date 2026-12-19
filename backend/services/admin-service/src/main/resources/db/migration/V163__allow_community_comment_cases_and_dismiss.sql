-- Community yorum raporları ve rapor reddi (DISMISS). Yalnız Community kaynağı genişler; mevcut gönderi vakaları,
-- kararlar ve denetim kayıtları aynen kalır. Tablo, kolon ve veri değişmez; yalnız izin verilen değerler genişler.
alter table moderation_cases drop constraint moderation_cases_target_type_check;
alter table moderation_cases add constraint moderation_cases_target_type_check
    check (target_type in ('POST', 'COMMENT'));

-- DISMISSED: rapor reddedildi, içerik değişmedi. Aynı hedefe yeni rapor gelirse vaka yeniden OPEN olur.
alter table moderation_cases drop constraint moderation_cases_status_check;
alter table moderation_cases add constraint moderation_cases_status_check
    check (status in ('OPEN', 'RESOLVED', 'DISMISSED'));

alter table moderation_actions drop constraint moderation_actions_action_check;
alter table moderation_actions add constraint moderation_actions_action_check
    check (action in ('HIDE', 'RESTORE', 'DISMISS'));
