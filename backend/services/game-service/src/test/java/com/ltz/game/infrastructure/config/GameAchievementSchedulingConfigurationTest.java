package com.ltz.game.infrastructure.config;

import com.ltz.game.application.service.GameAchievementSyncService;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class GameAchievementSchedulingConfigurationTest {
    @Test void forwardsOnlyTheConfiguredPilotIds() {
        var worker = mock(GameAchievementSyncService.class);
        new GameAchievementSchedulingConfiguration(worker, " 292030,1245620,1091500 ").refresh();
        verify(worker).refreshNext("292030,1245620,1091500");
    }

    @Test void refusesAnInvalidPilotFilter() {
        var worker = mock(GameAchievementSyncService.class);
        assertThrows(IllegalArgumentException.class, () -> new GameAchievementSchedulingConfiguration(worker, "292030,"));
    }
}
