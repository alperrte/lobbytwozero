package com.ltz.library.application.port;

import java.util.UUID;

/** Bu servisin oyun başına kalıcı kullanıcı referansları ve commit sonrası geçersizleşen türetilmiş önbellekleri. */
public interface GameIdentityReferences {
    /** Görünürlük/durum filtresi uygulanmadan oyuna bağlı kalıcı iş ilişkisi sayısı; kişisel veri döndürmez. */
    long count(UUID gameId);

    /** Kesin COMMITTED kararıyla aynı transaction'da çağrılır; yeniden üretilebilir önbellekleri temizler. */
    void invalidateDerivedData(UUID sourceGameId, UUID targetGameId);
}
