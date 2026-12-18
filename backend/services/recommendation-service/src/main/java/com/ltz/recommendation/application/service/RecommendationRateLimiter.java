package com.ltz.recommendation.application.service;

import com.ltz.recommendation.domain.exception.RecommendationRequestException;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Tek instance için bounded sabit pencere; dağıtık global limit iddiası yoktur. */
@Component
public class RecommendationRateLimiter {
    private static final long WINDOW_SECONDS = 60;
    private static final int MAX_ACTIVE_ACCOUNTS = 10000;
    private static final int MAX_GENERATIONS_PER_WINDOW = 10;
    private static final int MAX_ACTIONS_PER_WINDOW = 120;

    private final Map<UUID, Window> windows = new HashMap<>();
    private final Clock clock;
    @org.springframework.beans.factory.annotation.Autowired
    public RecommendationRateLimiter() { this(Clock.systemUTC()); }
    RecommendationRateLimiter(Clock clock) { this.clock = clock; }

    /**
     * Hesap başına sabit dakika penceresi uygular. Yeni dakikada eski pencereler atıldığı için harita
     * sınırsız büyümez; dolu haritada yeni hesap 503 alır ki bellek tüketimi saldırıyla şişirilemesin.
     * Üretim ve diğer işlemler ayrı sayaçlardır; sayaçlar yalnız bu instance'ın belleğindedir.
     */
    public synchronized void acquire(UUID account, boolean generation) {
        long minute = clock.instant().getEpochSecond() / WINDOW_SECONDS;
        windows.entrySet().removeIf(entry -> entry.getValue().minute != minute);
        if (!windows.containsKey(account) && windows.size() >= MAX_ACTIVE_ACCOUNTS) {
            throw new RecommendationRequestException(503, "RECOMMENDATION_BUSY");
        }
        Window window = windows.computeIfAbsent(account, id -> new Window(minute));
        if (generation ? ++window.generations > MAX_GENERATIONS_PER_WINDOW : ++window.actions > MAX_ACTIONS_PER_WINDOW) {
            throw new RecommendationRequestException(429, "RATE_LIMITED");
        }
    }

    public synchronized void erase(UUID account) { windows.remove(account); }
    private static final class Window {
        private final long minute;
        private int generations;
        private int actions;
        private Window(long minute) { this.minute = minute; }
    }
}
