-- Topluluk yorum bildirimleri (POST_COMMENTED) artık birleştirilmez: her yorum ve yanıt kendi satırıdır (kendi
-- commentId, postId ve oluşturulma zamanı). Hedef bazlı "okunmamış tek satır" kuralı yalnız bu türden kaldırılır;
-- mesaj, arkadaşlık, etkinlik ve oy bildirimlerinin birleştirme kuralı aynen kalır. Aynı olayın tekrar işlenmesi
-- uq_notifications_user_event (user_id, source_event_id) ve inbox ile engellenir. Mevcut satırlar değişmez: eski
-- birleştirilmiş yorum bildirimleri sayaçlarıyla olduğu gibi okunur.
DROP INDEX ux_notifications_unread_target;
CREATE UNIQUE INDEX ux_notifications_unread_target ON notifications (user_id, type, target_id)
    WHERE read_at IS NULL AND type <> 'POST_COMMENTED';
