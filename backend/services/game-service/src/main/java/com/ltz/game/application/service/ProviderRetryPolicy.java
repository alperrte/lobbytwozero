package com.ltz.game.application.service;

import com.ltz.game.domain.exception.ProviderException;
import java.time.Duration;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Beş otomatik tekrar; süreç yeniden başlasa da deneme sayısı DB'de korunur. */
@Component
public class ProviderRetryPolicy {
    private static final Set<String> TRANSIENT = Set.of(ProviderException.RATE_LIMITED, ProviderException.PROVIDER_UNAVAILABLE, ProviderException.PROVIDER_TRANSPORT_ERROR);
    private static final int MAX_RETRIES = 5;
    private static final Duration MIN_PAUSE = Duration.ofMinutes(1);
    private static final Duration MAX_PAUSE = Duration.ofHours(1);

    /**
     * Toplu taramanın hata sonrası duraklaması: geçici hatada artan geri çekilme (1 dakika - 1 saat), kalıcı hatada en uzun bekleme.
     *
     * @param consecutiveFailures bu hata dahil art arda başarısız deneme sayısı (en az 1)
     */
    public Duration scanPause(ProviderException error, int consecutiveFailures) {
        Duration delay = delay(error, Math.min(consecutiveFailures, MAX_RETRIES));
        if (delay == null) return MAX_PAUSE;
        Duration pause = consecutiveFailures >= 2 ? delay.multipliedBy(4) : delay;
        if (pause.compareTo(MIN_PAUSE) < 0) return MIN_PAUSE;
        return pause.compareTo(MAX_PAUSE) > 0 ? MAX_PAUSE : pause;
    }

    public Duration delay(ProviderException error, int failures) {
        if (failures < 1 || failures > MAX_RETRIES || !TRANSIENT.contains(error.code())) return null;
        Duration delay = Duration.ofSeconds(Math.min(300L, 5L << (failures - 1)));
        if (error.code().equals(ProviderException.RATE_LIMITED) && delay.compareTo(Duration.ofSeconds(60)) < 0)
            delay = Duration.ofSeconds(60);
        Duration requested = error.retryAfter();
        if (requested != null && requested.compareTo(delay) > 0) delay = requested;
        // Üst sınırı aşan Retry-After erken çağrıya çevrilmez; operatör müdahalesi beklenir.
        return delay.compareTo(Duration.ofDays(1)) > 0 ? null : delay;
    }
}
