package com.ltz.game.infrastructure.config;

import com.ltz.game.application.service.GameAchievementSyncService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "ltz.game.achievements.sync.enabled", havingValue = "true")
public class GameAchievementSchedulingConfiguration {
    private final GameAchievementSyncService sync;

    private final String steamAppIds;

    public GameAchievementSchedulingConfiguration(GameAchievementSyncService sync,
            @Value("${ltz.game.achievements.sync.steam-app-ids:}") String steamAppIds) {
        this.sync = sync;
        this.steamAppIds = steamAppIds.strip();
        if (!this.steamAppIds.matches("(?:[1-9][0-9]{0,9}(?:,[1-9][0-9]{0,9}){0,49})?")) {
            throw new IllegalArgumentException("Invalid Steam achievement pilot App IDs");
        }
    }

    @Scheduled(fixedDelayString = "${ltz.game.achievements.sync.delay:PT10S}", initialDelay = 60000)
    public void refresh() { sync.refreshNext(steamAppIds); }
}
