package com.ltz.social.application.service;

import java.time.Clock;
import java.time.Duration;

import org.springframework.scheduling.TaskScheduler;

import com.ltz.social.infrastructure.config.ProjectionBackfillProperties;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Geçmiş aktarımını açılışı bekletmeden başlatır ve teslim hatasında artan aralıklarla yeniden dener; böylece Auth ya da
 * User, Social'dan sonra hazır olduğunda aktarım yeniden başlatma gerekmeden tamamlanır.
 * <p>
 * Deneme sayısı sınırlıdır: aktarım bitince, servis kimliği hiç tanımlı değilse ya da {@code maxAttempts} dolunca yeni
 * deneme planlanmaz. Her deneme baştan başlar; olay kimlikleri sabit olduğu için tekrar güvenlidir.
 */
@Slf4j
@RequiredArgsConstructor
public class UserProjectionBackfillJob {

    private final UserProjectionBackfill backfill;
    private final TaskScheduler scheduler;
    private final Clock clock;
    private final ProjectionBackfillProperties properties;

    /** İlk denemeyi arka planda başlatır. */
    public void start() {
        schedule(1, Duration.ZERO);
    }

    private void schedule(int attempt, Duration delay) {
        scheduler.schedule(() -> attempt(attempt), clock.instant().plus(delay));
    }

    private void attempt(int attempt) {
        if (completed() || !backfill.isConfigured()) {
            return;
        }
        if (attempt >= properties.maxAttempts()) {
            log.error("User projection backfill gave up after {} attempts; restart the service once Auth and User are up",
                    attempt);
            return;
        }
        Duration delay = delayAfter(attempt);
        log.info("User projection backfill will retry in {} (attempt {}/{})", delay, attempt + 1,
                properties.maxAttempts());
        schedule(attempt + 1, delay);
    }

    /**
     * Beklenmeyen hata (ör. veritabanı kesintisi) da teslim hatası gibi yeniden denenir; aksi halde zamanlayıcı hatayı
     * yalnız loglar ve aktarım servis yeniden başlatılana kadar hiç tamamlanmaz.
     */
    private boolean completed() {
        try {
            return backfill.run().complete();
        } catch (RuntimeException exception) {
            log.warn("User projection backfill failed unexpectedly", exception);
            return false;
        }
    }

    /** İlk bekleyiş her başarısız denemede ikiye katlanır, üst sınırı aşmaz. */
    private Duration delayAfter(int attempt) {
        Duration delay = properties.initialBackoff();
        for (int i = 1; i < attempt && delay.compareTo(properties.maxBackoff()) < 0; i++) {
            delay = delay.multipliedBy(2);
        }
        return delay.compareTo(properties.maxBackoff()) > 0 ? properties.maxBackoff() : delay;
    }
}
