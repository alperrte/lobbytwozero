package com.ltz.messaging.application.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Kimin siteyi şu an kullandığı. İstemci her sayfada okunmamış sayısını 30 sn'de bir sorar; son sorgudan
 * {@link #ONLINE_FOR} geçince kullanıcı çevrimdışı sayılır. Yalnız bellekte tutulur, hiçbir yere yazılmaz (geçmiş yok).
 * Bilinen sınır: örnek başınadır; birden çok messaging örneğinde ortak bir depo gerekir.
 */
@Component
public class PresenceTracker {

    static final Duration ONLINE_FOR = Duration.ofSeconds(75);

    private final Map<UUID, Instant> lastSeen = new ConcurrentHashMap<>();
    private final Clock clock;

    public PresenceTracker(Clock clock) {
        this.clock = clock;
    }

    /** Kullanıcı az önce görüldü. */
    public void seen(UUID userId) {
        lastSeen.put(userId, clock.instant());
    }

    /** Yakın zamanda görüldüyse çevrimiçi sayılır. */
    public boolean isOnline(UUID userId) {
        Instant seen = lastSeen.get(userId);
        return seen != null && seen.isAfter(clock.instant().minus(ONLINE_FOR));
    }

    /** Süresi geçen kayıtları atar. */
    @Scheduled(fixedDelay = 60_000)
    public void evictStale() {
        Instant cutoff = clock.instant().minus(ONLINE_FOR);
        lastSeen.values().removeIf(seen -> !seen.isAfter(cutoff));
    }

    int size() {
        return lastSeen.size();
    }
}
