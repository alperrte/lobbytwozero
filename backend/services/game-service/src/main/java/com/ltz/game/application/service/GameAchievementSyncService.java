package com.ltz.game.application.service;

import com.ltz.game.application.port.GameProvider;
import com.ltz.game.domain.entity.Game;
import com.ltz.game.domain.exception.GameIdentityCoordinationException;
import com.ltz.game.domain.exception.ProviderException;
import com.ltz.game.infrastructure.persistence.repository.GameAchievementSyncRepository;
import com.ltz.game.infrastructure.persistence.repository.GameAchievementSyncRepository.Target;
import com.ltz.game.infrastructure.persistence.repository.GameRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class GameAchievementSyncService {
    private static final Logger LOG = LoggerFactory.getLogger(GameAchievementSyncService.class);
    static final Duration FRESHNESS = Duration.ofDays(30);
    static final Duration EMPTY_FRESHNESS = Duration.ofDays(90);
    private static final int MAX_PRIORITY_JOBS = 3;
    private static final Duration LEASE = Duration.ofMinutes(5);
    private final GameProvider provider;
    private final GameAchievementSyncRepository sync;
    private final GameRepository games;
    private final GameIdentityLocalGuard guard;
    private final Clock clock;
    private final TransactionTemplate transaction;
    private final AchievementDemand demand;
    private int priorityJobs;
    private boolean retryTurn = true;
    private Instant pausedUntil = Instant.MIN;

    public GameAchievementSyncService(GameProvider provider, GameAchievementSyncRepository sync, GameRepository games,
            GameIdentityLocalGuard guard, Clock clock, PlatformTransactionManager manager, AchievementDemand demand) {
        this.provider = provider;
        this.sync = sync;
        this.games = games;
        this.guard = guard;
        this.clock = clock;
        this.demand = demand;
        this.transaction = new TransactionTemplate(manager);
    }

    public void refreshNext() { refreshNext(""); }

    public synchronized void refreshNext(String steamAppIds) {
        Instant now = clock.instant();
        if (now.isBefore(pausedUntil) || !provider.achievementsEnabled() || !provider.backgroundWorkAllowed()) return;
        if (priorityJobs >= MAX_PRIORITY_JOBS) {
            priorityJobs = 0;
            var oldest = backgroundTarget(now, steamAppIds);
            if (oldest.isPresent()) {
                refresh(oldest.get(), now);
                return;
            }
        }
        var target = sync.requested(now, steamAppIds, demand.candidates(true))
                .or(() -> sync.due(now, steamAppIds, true))
                .or(() -> sync.requested(now, steamAppIds, demand.candidates(false)));
        if (target.isPresent()) {
            priorityJobs++;
            refresh(target.get(), now);
        } else {
            priorityJobs = 0;
            backgroundTarget(now, steamAppIds).ifPresent(candidate -> refresh(candidate, now));
        }
    }

    private Optional<Target> backgroundTarget(Instant now, String steamAppIds) {
        boolean preferRetry = retryTurn;
        retryTurn = !retryTurn;
        if (preferRetry) {
            return sync.retryDue(now, steamAppIds).or(() -> sync.due(now, steamAppIds, false));
        }
        return sync.due(now, steamAppIds, false);
    }

    private void refresh(Target target, Instant now) {
        demand.remove(target.gameId());
        UUID lease = UUID.randomUUID();
        if (!sync.claim(target, lease, now, now.plus(LEASE))) return;
        try {
            List<GameProvider.Achievement> items = provider.achievements(target.externalId());
            transaction.executeWithoutResult(_ -> publish(target, lease, items));
        } catch (ProviderException error) {
            failure(target, lease, error);
        } catch (GameIdentityCoordinationException _) {
            sync.finish(target, lease, "UNAVAILABLE", null, clock.instant().plus(LEASE), target.failures());
        }
    }

    private void publish(Target target, UUID lease, List<GameProvider.Achievement> items) {
        guard.requireWritable(target.gameId());
        if (games.lockGame(target.gameId()).filter(Game::isActive).isEmpty()
                || !target.externalId().equals(sync.steamAppId(target.gameId()))) return;
        Instant now = clock.instant();
        if (sync.finish(target, lease, items.isEmpty() ? "EMPTY" : "AVAILABLE", now, now.plus(items.isEmpty() ? EMPTY_FRESHNESS : FRESHNESS), 0)) {
            sync.replace(target.gameId(), items, now);
        }
    }

    private void failure(Target target, UUID lease, ProviderException error) {
        int failures = Math.min(12, target.failures() + 1);
        Duration delay = Duration.ofMinutes(Math.min(1440, 1L << failures));
        if (error.retryAfter() != null && error.retryAfter().compareTo(delay) > 0) {
            delay = error.retryAfter().compareTo(Duration.ofDays(7)) > 0 ? Duration.ofDays(7) : error.retryAfter();
        }
        if (ProviderException.PROVIDER_REQUEST_REJECTED.equals(error.code())) delay = Duration.ofDays(7);
        Instant now = clock.instant();
        if (ProviderException.RATE_LIMITED.equals(error.code()) || ProviderException.PROVIDER_ACCESS_DENIED.equals(error.code())
                || ProviderException.PROVIDER_UNAVAILABLE.equals(error.code()) || ProviderException.PROVIDER_TRANSPORT_ERROR.equals(error.code())) {
            pausedUntil = now.plus(delay);
        }
        Instant nextAttempt = now.plus(delay);
        if (sync.finish(target, lease, "UNAVAILABLE", null, nextAttempt, failures)) {
            LOG.info("Steam achievement sync deferred for AppID {}: code={}, failures={}, nextAttempt={}",
                    target.externalId(), error.code(), failures, nextAttempt);
        }
    }
}
