package com.ltz.auth.infrastructure.config;

import java.time.Clock;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Temel yapılandırma: ayar sınıflarını kaydeder ve ortak saat bean'ini verir. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({
        VerificationProperties.class,
        PasswordHashingProperties.class,
        RequestLimitProperties.class,
        JwtProperties.class,
        SessionProperties.class,
        AttemptProperties.class,
        TwoFactorProperties.class
})
public class AuthApplicationConfig {

    // Saat enjekte edilir; testler süre dolumlarını beklemeden deneyebilir.
    /** Uygulamanın UTC saati. */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
