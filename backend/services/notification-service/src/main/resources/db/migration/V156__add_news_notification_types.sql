-- Haber bildirimleri (content-service, 2026-12-19; Nisa'nın açık izniyle yalnız bu entegrasyon için): habere yukarı oy
-- (NEWS_UPVOTED) ve habere yorum/yanıt (NEWS_COMMENTED). Hedef haberdir (content-service'in REF'i, hedef türü NEWS). Yorum
-- kimliği ve yanıt bilgisi params içinde tutulur; içerik metni saklanmaz. Mevcut türler, hedef türleri ve satırlar aynen
-- korunur. Haber yorum bildirimi de topluluk yorumları gibi birleştirilmez (V155): her yorum kendi satırıdır; tekrar işleme
-- uq_notifications_user_event (user_id, source_event_id) ve inbox ile engellenir. Oy bildirimleri haber başına birleşir.
ALTER TABLE notifications
    DROP CONSTRAINT notifications_type_check,
    ADD CONSTRAINT notifications_type_check
        CHECK (type IN ('MESSAGE', 'FRIEND_REQUEST', 'FRIEND_REQUEST_ACCEPTED',
                        'EVENT_REMINDER', 'EVENT_CANCELLED', 'EVENT_UPDATED',
                        'POST_UPVOTED', 'POST_DOWNVOTED', 'POST_COMMENTED',
                        'NEWS_UPVOTED', 'NEWS_COMMENTED')),
    DROP CONSTRAINT notifications_target_type_check,
    ADD CONSTRAINT notifications_target_type_check
        CHECK (target_type IN ('CONVERSATION', 'USER', 'EVENT', 'POST', 'NEWS'));

DROP INDEX ux_notifications_unread_target;
CREATE UNIQUE INDEX ux_notifications_unread_target ON notifications (user_id, type, target_id)
    WHERE read_at IS NULL AND type NOT IN ('POST_COMMENTED', 'NEWS_COMMENTED');
