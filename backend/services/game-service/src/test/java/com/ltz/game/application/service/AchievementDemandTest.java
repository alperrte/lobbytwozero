package com.ltz.game.application.service;

import com.ltz.game.application.port.GameProvider;
import com.ltz.game.infrastructure.persistence.repository.GameAchievementSyncRepository;
import com.ltz.game.infrastructure.persistence.repository.GameAchievementSyncRepository.Target;
import com.ltz.game.infrastructure.persistence.repository.GameRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AchievementDemandTest {
    @Test void panelUpgradesExistingVisitWithoutDuplicatingTheJob() {
        var demand = new AchievementDemand(Clock.fixed(Instant.EPOCH, ZoneOffset.UTC));
        var viewed = UUID.randomUUID();
        var selected = UUID.randomUUID();
        demand.touch(viewed, false);
        demand.touch(selected, false);
        demand.touch(selected, true);
        demand.touch(selected, false);
        assertEquals(List.of(selected, viewed), demand.candidates(true));
        demand.remove(selected);
        assertEquals(List.of(viewed), demand.candidates(true));
        assertTrue(demand.candidates(false).isEmpty());
    }

    @Test void oldestCatalogJobGetsTheFourthSlotEvenWhenPanelDemandContinues() {
        var clock = Clock.fixed(Instant.EPOCH, ZoneOffset.UTC);
        var demand = new AchievementDemand(clock);
        var provider = mock(GameProvider.class);
        var repository = mock(GameAchievementSyncRepository.class);
        var service = new GameAchievementSyncService(provider, repository, mock(GameRepository.class),
                mock(GameIdentityLocalGuard.class), clock, mock(PlatformTransactionManager.class), demand);
        var oldest = new Target(UUID.randomUUID(), "100", 0);
        var panels = List.of(new Target(UUID.randomUUID(), "101", 0),
                new Target(UUID.randomUUID(), "102", 0), new Target(UUID.randomUUID(), "103", 0));
        when(provider.achievementsEnabled()).thenReturn(true);
        when(provider.backgroundWorkAllowed()).thenReturn(true);
        when(repository.due(clock.instant(), "", false)).thenReturn(Optional.of(oldest));
        for (Target panel : panels) {
            when(repository.requested(clock.instant(), "", List.of(panel.gameId()))).thenReturn(Optional.of(panel));
            demand.touch(panel.gameId(), true);
            service.refreshNext();
        }

        demand.touch(UUID.randomUUID(), true);
        service.refreshNext();

        var order = inOrder(repository);
        for (Target panel : panels) {
            order.verify(repository).claim(eq(panel), any(), eq(clock.instant()), any());
        }
        order.verify(repository).claim(eq(oldest), any(), eq(clock.instant()), any());
    }

    @Test void overdueRetryGetsABackgroundTurnEvenWithUnprocessedCatalogGames() {
        var clock = Clock.fixed(Instant.EPOCH, ZoneOffset.UTC);
        var provider = mock(GameProvider.class);
        var repository = mock(GameAchievementSyncRepository.class);
        var service = new GameAchievementSyncService(provider, repository, mock(GameRepository.class),
                mock(GameIdentityLocalGuard.class), clock, mock(PlatformTransactionManager.class), new AchievementDemand(clock));
        var retry = new Target(UUID.randomUUID(), "100", 1);
        var catalog = new Target(UUID.randomUUID(), "101", 0);
        when(provider.achievementsEnabled()).thenReturn(true);
        when(provider.backgroundWorkAllowed()).thenReturn(true);
        when(repository.retryDue(clock.instant(), "")).thenReturn(Optional.of(retry));
        when(repository.due(clock.instant(), "", false)).thenReturn(Optional.of(catalog));

        service.refreshNext();
        service.refreshNext();

        var order = inOrder(repository);
        order.verify(repository).claim(eq(retry), any(), eq(clock.instant()), any());
        order.verify(repository).claim(eq(catalog), any(), eq(clock.instant()), any());
    }
}
