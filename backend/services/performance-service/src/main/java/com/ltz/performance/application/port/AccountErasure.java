package com.ltz.performance.application.port;

import java.util.UUID;

/**
 * Hesap silme portu: Auth hesabı sildiğinde Performance'taki tüm kişisel kayıtların kaldırılmasını sağlar.
 * Altyapı katmanı uygular; uygulama katmanı veritabanı ayrıntısını bilmez.
 */
public interface AccountErasure {
    /** @return silme tamamlandıysa true; kalan kayıt varsa false (çağıran 503 ile yeniden denetir). */
    boolean erase(UUID accountId);
}
