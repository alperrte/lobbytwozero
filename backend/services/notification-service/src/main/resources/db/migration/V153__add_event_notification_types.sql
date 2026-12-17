-- Etkinlik bildirimleri (event-service, NOT-EVT-01/02/03): başlamadan önce hatırlatma, iptal ve güncelleme. Hedef
-- etkinliktir (event-service'in REF'i). Etkinlik adı ve zamanları params içinde anlık görüntü olarak saklanır.
ALTER TABLE notifications
    DROP CONSTRAINT notifications_type_check,
    ADD CONSTRAINT notifications_type_check
        CHECK (type IN ('MESSAGE', 'FRIEND_REQUEST', 'FRIEND_REQUEST_ACCEPTED',
                        'EVENT_REMINDER', 'EVENT_CANCELLED', 'EVENT_UPDATED')),
    DROP CONSTRAINT notifications_target_type_check,
    ADD CONSTRAINT notifications_target_type_check CHECK (target_type IN ('CONVERSATION', 'USER', 'EVENT'));
