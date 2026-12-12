package com.ltz.game.infrastructure.config;

import com.ltz.game.application.port.GameIdentityParticipantPort;
import com.ltz.game.application.port.ServiceTokenPort;
import com.ltz.game.application.service.GameIdentityCoordinator;
import com.ltz.game.infrastructure.client.GameIdentityParticipantClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.client.RestClient;

/**
 * GAME-26 koordinasyonu: katılımcı istemcisi ve kurtarma/teslim işçisi. İşçi koordinasyon bayrağından bağımsız çalışır:
 * bayrak kapatılsa bile daha önce açılmış operasyonların kararı ve teslimi tamamlanmalıdır (tablolar boşken maliyeti iki ucuz sorgudur).
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(GameIdentityCoordinationProperties.class)
@EnableScheduling
public class GameIdentityCoordinationConfiguration {

    @Bean
    GameIdentityParticipantPort gameIdentityParticipantClient(RestClient.Builder builder, ServiceTokenPort tokens,
            GameIdentityCoordinationProperties properties) {
        return new GameIdentityParticipantClient(builder, tokens, properties);
    }

    /** Karar verilmemiş eski operasyonları iptal eder ve bekleyen finalize teslimlerini yeniden dener. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(name = "ltz.game.identity.coordination.worker", havingValue = "true", matchIfMissing = true)
    static class Worker {
        private final GameIdentityCoordinator coordinator;

        Worker(GameIdentityCoordinator coordinator) {
            this.coordinator = coordinator;
        }

        @Scheduled(fixedDelayString = "${ltz.game.identity.coordination.poll-interval:PT15S}",
                initialDelayString = "${ltz.game.identity.coordination.initial-delay:PT30S}")
        void recover() {
            coordinator.abortStale();
            coordinator.redeliver();
        }
    }
}
