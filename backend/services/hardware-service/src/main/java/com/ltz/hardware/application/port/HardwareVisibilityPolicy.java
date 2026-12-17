package com.ltz.hardware.application.port;

import java.util.UUID;

/**
 * Güvenilir User/Social kararı; istek başlıkları veya istemcinin bildirdiği ilişki bilgisi kullanılmaz.
 * {@code allowed}: doğrulanmış genel görünürlük var ve iki yönde de engel yok.
 * {@code friends}: doğrulanmış arkadaşlık var. Bilinmeyen, engelli veya alınamayan karar reddedilir.
 */
public interface HardwareVisibilityPolicy {
    record Decision(boolean allowed, boolean friends) { }
    Decision evaluate(UUID viewerId, UUID ownerId);
}
