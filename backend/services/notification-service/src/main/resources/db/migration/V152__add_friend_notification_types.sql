-- Arkadaşlık bildirimleri (SOC-13): istek alıcıya, kabul isteği gönderene. Hedef, karşı tarafın hesabıdır.
ALTER TABLE notifications
    DROP CONSTRAINT notifications_type_check,
    ADD CONSTRAINT notifications_type_check
        CHECK (type IN ('MESSAGE', 'FRIEND_REQUEST', 'FRIEND_REQUEST_ACCEPTED')),
    DROP CONSTRAINT notifications_target_type_check,
    ADD CONSTRAINT notifications_target_type_check CHECK (target_type IN ('CONVERSATION', 'USER'));
