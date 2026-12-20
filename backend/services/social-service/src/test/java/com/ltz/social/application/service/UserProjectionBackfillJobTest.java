package com.ltz.social.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.TaskScheduler;

import com.ltz.social.infrastructure.config.ProjectionBackfillProperties;

/**
 * Geçmiş aktarımının yeniden deneme takvimi: başarısızlıkta artan aralıkla yeniden planlanır; tamamlanınca, servis
 * kimliği yoksa ya da deneme hakkı bitince yeni iş planlanmaz.
 */
class UserProjectionBackfillJobTest {

    private static final Instant NOW = Instant.parse("2026-12-20T10:00:00Z");
    private static final UserProjectionBackfill.Result INTERRUPTED = new UserProjectionBackfill.Result(0, 0, false);
    private static final UserProjectionBackfill.Result FINISHED = new UserProjectionBackfill.Result(3, 1, true);

    private final UserProjectionBackfill backfill = mock(UserProjectionBackfill.class);
    private final TaskScheduler scheduler = mock(TaskScheduler.class);
    private final List<Runnable> tasks = new ArrayList<>();
    private final List<Duration> delays = new ArrayList<>();

    @BeforeEach
    void setUp() {
        when(backfill.isConfigured()).thenReturn(true);
        when(scheduler.schedule(any(Runnable.class), any(Instant.class))).thenAnswer(call -> {
            tasks.add(call.getArgument(0));
            delays.add(Duration.between(NOW, call.<Instant>getArgument(1)));
            return null;
        });
    }

    @Test
    void acilisAktarimiBeklemezIlkDenemeArkaPlandaCalisir() {
        job(5).start();

        assertThat(delays).containsExactly(Duration.ZERO);
        verify(backfill, times(0)).run();
    }

    @Test
    void sonradanHazirOlundugundaTamamlanirVeYeniDenemePlanlanmaz() {
        when(backfill.run()).thenReturn(INTERRUPTED, INTERRUPTED, FINISHED);

        job(10).start();
        runAllPlanned();

        verify(backfill, times(3)).run();
        assertThat(delays).containsExactly(Duration.ZERO, Duration.ofSeconds(5), Duration.ofSeconds(10));
    }

    @Test
    void bekleyisIkiyeKatlanirUstSiniriAsmazVeDenemeSayisiSinirlidir() {
        when(backfill.run()).thenReturn(INTERRUPTED);

        job(6).start();
        runAllPlanned();

        verify(backfill, times(6)).run();
        assertThat(delays).containsExactly(Duration.ZERO, Duration.ofSeconds(5), Duration.ofSeconds(10),
                Duration.ofSeconds(20), Duration.ofSeconds(30), Duration.ofSeconds(30));
    }

    @Test
    void beklenmeyenHatadaDaYenidenDenenir() {
        when(backfill.run()).thenThrow(new IllegalStateException("database unavailable")).thenReturn(FINISHED);

        job(10).start();
        runAllPlanned();

        verify(backfill, times(2)).run();
        assertThat(delays).containsExactly(Duration.ZERO, Duration.ofSeconds(5));
    }

    @Test
    void servisKimligiYoksaYenidenDenenmez() {
        when(backfill.isConfigured()).thenReturn(false);
        when(backfill.run()).thenReturn(INTERRUPTED);

        job(10).start();
        runAllPlanned();

        verify(backfill, times(1)).run();
        assertThat(tasks).hasSize(1);
    }

    /** Planlanan işleri, çalışırken planladıkları yenileriyle birlikte sırayla yürütür. */
    private void runAllPlanned() {
        for (int next = 0; next < tasks.size(); next++) {
            tasks.get(next).run();
        }
    }

    private UserProjectionBackfillJob job(int maxAttempts) {
        return new UserProjectionBackfillJob(backfill, scheduler, Clock.fixed(NOW, ZoneOffset.UTC),
                new ProjectionBackfillProperties(true, 200, maxAttempts, Duration.ofSeconds(5),
                        Duration.ofSeconds(30)));
    }
}
