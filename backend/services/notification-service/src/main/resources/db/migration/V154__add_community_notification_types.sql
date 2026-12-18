-- Topluluk bildirimleri (community-service, COM-18): gönderiye yukarı oy, aşağı oy ve yorum (yoruma yanıt dahil).
-- Hedef gönderidir (community-service'in REF'i). Yorum kimliği ve yanıt bilgisi params içinde tutulur; içerik metni
-- saklanmaz. Mevcut türler ve hedef türleri aynen korunur.
ALTER TABLE notifications
    DROP CONSTRAINT notifications_type_check,
    ADD CONSTRAINT notifications_type_check
        CHECK (type IN ('MESSAGE', 'FRIEND_REQUEST', 'FRIEND_REQUEST_ACCEPTED',
                        'EVENT_REMINDER', 'EVENT_CANCELLED', 'EVENT_UPDATED',
                        'POST_UPVOTED', 'POST_DOWNVOTED', 'POST_COMMENTED')),
    DROP CONSTRAINT notifications_target_type_check,
    ADD CONSTRAINT notifications_target_type_check
        CHECK (target_type IN ('CONVERSATION', 'USER', 'EVENT', 'POST'));
