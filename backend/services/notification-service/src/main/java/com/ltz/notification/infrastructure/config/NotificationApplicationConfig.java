package com.ltz.notification.infrastructure.config;

import java.time.Clock;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({AuthProperties.class, RetentionProperties.class})
@EnableScheduling
public class NotificationApplicationConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
