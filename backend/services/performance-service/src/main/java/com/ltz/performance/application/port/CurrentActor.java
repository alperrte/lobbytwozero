package com.ltz.performance.application.port;

import java.util.UUID;

/**
 * Çağıranın doğrulanmış kimliğini uygulama katmanına soyutlar; denetleyiciler güvenlik bağlamına doğrudan bağlanmaz.
 */
public interface CurrentActor {
    /** Doğrulanmış kullanıcı kimliği; silinmekte olan hesap için reddeder. */
    UUID requireUserId();
}
