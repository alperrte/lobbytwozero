package com.ltz.game.application.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class AchievementDemand {
    static final Duration RECENT = Duration.ofMinutes(15);
    private static final Duration RETENTION = Duration.ofHours(2);
    private static final int LIMIT = 1024;
    private final Clock clock;
    private final LinkedHashMap<UUID, Visit> visits = new LinkedHashMap<>();

    private record Visit(Instant time, boolean panel) { }

    public AchievementDemand(Clock clock) { this.clock = clock; }

    public synchronized void touch(UUID gameId, boolean panel) {
        Instant now = clock.instant();
        Visit prior = visits.remove(gameId);
        if (visits.size() >= LIMIT) visits.pollFirstEntry();
        visits.put(gameId, new Visit(now, panel || (prior != null && prior.panel() && recent(prior, now))));
    }

    synchronized List<UUID> candidates(boolean recent) {
        Instant now = clock.instant();
        visits.values().removeIf(visit -> visit.time().plus(RETENTION).isBefore(now));
        return visits.entrySet().stream().filter(entry -> recent(entry.getValue(), now) == recent)
                .sorted(Comparator.<Map.Entry<UUID, Visit>, Boolean>comparing(entry -> entry.getValue().panel()).reversed()
                        .thenComparing(entry -> entry.getValue().time()))
                .map(Map.Entry::getKey).toList();
    }

    synchronized void remove(UUID gameId) { visits.remove(gameId); }

    private static boolean recent(Visit visit, Instant now) { return visit.time().plus(RECENT).isAfter(now); }
}
