-- HW-13/HW-14: moderasyonla kaldırılan donanım incelemesi ve indirim gönderisi bildirimleri (hardware-service,
-- ContentRemoved). Hedef incelemede ürün, gönderide indirim listesidir. Mevcut türler (V156 haber türleri dahil), hedef
-- türleri ve birleştirme dışı türler aynen korunur.
ALTER TABLE notifications
    DROP CONSTRAINT notifications_type_check,
    ADD CONSTRAINT notifications_type_check
        CHECK (type IN ('MESSAGE', 'FRIEND_REQUEST', 'FRIEND_REQUEST_ACCEPTED',
                        'EVENT_REMINDER', 'EVENT_CANCELLED', 'EVENT_UPDATED',
                        'POST_UPVOTED', 'POST_DOWNVOTED', 'POST_COMMENTED',
                        'NEWS_UPVOTED', 'NEWS_COMMENTED',
                        'HARDWARE_REVIEW_REMOVED', 'DEAL_POST_REMOVED')),
    DROP CONSTRAINT notifications_target_type_check,
    ADD CONSTRAINT notifications_target_type_check
        CHECK (target_type IN ('CONVERSATION', 'USER', 'EVENT', 'POST', 'NEWS', 'HARDWARE_PRODUCT', 'DEAL_LIST'));

-- Moderasyon bildiriminde işlemi yapan kullanıcıya gösterilmez; aktör saklanmaz.
ALTER TABLE notifications ALTER COLUMN actor_id DROP NOT NULL;

-- Her kaldırma kendi bildirimidir (ör. aynı ürünün incelemesi geri açılıp yeniden gizlenebilir): kaldırma türleri
-- "okunmamış tek satır" kuralının dışındadır. Aynı olayın tekrarı uq_notifications_user_event ile engellenir.
DROP INDEX ux_notifications_unread_target;
CREATE UNIQUE INDEX ux_notifications_unread_target ON notifications (user_id, type, target_id)
    WHERE read_at IS NULL
        AND type NOT IN ('POST_COMMENTED', 'NEWS_COMMENTED', 'HARDWARE_REVIEW_REMOVED', 'DEAL_POST_REMOVED');
