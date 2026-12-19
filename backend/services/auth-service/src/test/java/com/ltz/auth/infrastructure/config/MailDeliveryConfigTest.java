package com.ltz.auth.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;

import com.ltz.auth.TestServiceTokens;
import com.ltz.auth.application.port.VerificationCodeMailPort;
import com.ltz.auth.infrastructure.client.DevSmtpVerificationMailAdapter;
import com.ltz.auth.infrastructure.client.HttpMailServiceAdapter;
import com.ltz.auth.infrastructure.client.HttpUserLocaleClient;
import com.ltz.auth.infrastructure.security.ServiceTokenIssuer;
import com.ltz.auth.infrastructure.client.MailServiceUnavailableAdapter;

/** Profil izolasyonu ve production fail-fast: development adaptörü hiçbir prod kombinasyonunda açılmaz. */
class MailDeliveryConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
            .withUserConfiguration(MailDeliveryConfig.class, DevSmtpMailConfig.class,
                    MailServiceUnavailableAdapter.class, HttpMailServiceAdapter.class, HttpUserLocaleClient.class)
            .withPropertyValues(
                    "ltz.auth.mail.dev-smtp.host=localhost",
                    "ltz.auth.mail.dev-smtp.port=1025",
                    "ltz.auth.mail.dev-smtp.connect-timeout=PT1S",
                    "ltz.auth.mail.dev-smtp.read-timeout=PT1S",
                    "ltz.auth.mail.dev-smtp.from=no-reply@ltz.local");

    /** Profil yokken teslimi reddeden adaptör seçilir. */
    @Test
    void profilYokkenVarsayilanAdaptorTeslimiReddeder() {
        runner.withPropertyValues("ltz.auth.mail.adapter=unavailable")
                .run(context -> assertThat(context).hasNotFailed()
                        .getBean(VerificationCodeMailPort.class).isInstanceOf(MailServiceUnavailableAdapter.class));
    }

    /** dev profilinde Mailpit SMTP adaptörü seçilir. */
    @Test
    void devProfilindeMailpitAdaptoruSecilir() {
        runner.withPropertyValues("spring.profiles.active=dev", "ltz.auth.mail.adapter=dev-smtp")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(VerificationCodeMailPort.class))
                            .isInstanceOf(DevSmtpVerificationMailAdapter.class);
                    assertThat(context).doesNotHaveBean(MailServiceUnavailableAdapter.class);
                });
    }

    /** dev profilinde SMTP adaptörü kapatılabilir. */
    @Test
    void devProfilindeAdaptorKapatilabilir() {
        runner.withPropertyValues("spring.profiles.active=dev", "ltz.auth.mail.adapter=unavailable")
                .run(context -> assertThat(context).hasNotFailed()
                        .doesNotHaveBean(DevSmtpVerificationMailAdapter.class));
    }

    /** prod profilinde üretim adaptörü yoksa başlamaz. */
    @Test
    void prodProfilindeProductionAdaptoruYoksaBaslamaz() {
        runner.withPropertyValues("spring.profiles.active=prod", "ltz.auth.mail.adapter=unavailable")
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().rootCause().hasMessageContaining("mail-service"));
    }

    /** prod profilinde Mail Service adaptörüyle başlar. */
    @Test
    void prodProfilindeMailServiceAdaptoruIleBaslar() {
        runner.withUserConfiguration(DeletionMailTargetConfig.class)
                .withPropertyValues("spring.profiles.active=prod", "ltz.auth.mail.adapter=mail-service")
                .run(context -> assertThat(context).hasNotFailed()
                        .getBean(VerificationCodeMailPort.class).isInstanceOf(HttpMailServiceAdapter.class));
    }

    /** Mail hedef adresi olmadan Mail Service adaptörü başlamaz. */
    @Test
    void mailServiceAdaptoruMailHedefAdresiOlmadanBaslamaz() {
        runner.withPropertyValues("spring.profiles.active=prod", "ltz.auth.mail.adapter=mail-service")
                .run(context -> assertThat(context).hasFailed());
    }

    /** Adaptör, hesap silme ayarlarındaki {@code mail} hedefini kullanır. */
    @Configuration(proxyBeanMethods = false)
    static class DeletionMailTargetConfig {

        /** Yalnız mail hedefi olan silme ayarı sağlar. */
        @Bean
        DeletionProperties deletionProperties() {
            URI mail = URI.create("https://mail-service:8080");
            return new DeletionProperties(Set.of("mail"), Map.of("mail", mail), Duration.ofSeconds(1),
                    Duration.ofMinutes(30), Duration.ofSeconds(60), Duration.ofMinutes(10),
                    URI.create("https://ltz.example/account/delete"), false, Duration.ofSeconds(30), 20,
                    Duration.ofMinutes(2), Duration.ofMinutes(1), Duration.ofHours(6), 10, Duration.ofDays(14));
        }

        /** Sistem saatini sağlar. */
        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }

        /** Test servis token üreticisini sağlar. */
        @Bean
        ServiceTokenIssuer serviceTokenIssuer() {
            return TestServiceTokens.issuer(Clock.systemUTC());
        }
    }

    /** prod'da dev adaptörü istenirse başlamaz. */
    @Test
    void prodProfilindeDevAdaptoruIstenirseBaslamaz() {
        runner.withPropertyValues("spring.profiles.active=prod", "ltz.auth.mail.adapter=dev-smtp")
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().rootCause().hasMessageContaining("never with 'prod'"));
    }

    /** dev ve prod birlikteyken dev adaptörü istenirse başlamaz. */
    @Test
    void devVeProdBirlikteSeciliyseDevAdaptoruIstenirseBaslamaz() {
        runner.withPropertyValues("spring.profiles.active=dev,prod", "ltz.auth.mail.adapter=dev-smtp")
                .run(context -> assertThat(context).hasFailed());
    }

    /** dev profili olmadan dev adaptörü istenirse başlamaz. */
    @Test
    void devProfiliOlmadanDevAdaptoruIstenirseBaslamaz() {
        runner.withPropertyValues("ltz.auth.mail.adapter=dev-smtp", "spring.profiles.active=test")
                .run(context -> assertThat(context).hasFailed());
    }

    /** Koruma denetimi olmasa bile prod varken dev adaptörü yüklenmez. */
    @Test
    void korumaDenetimiOlmasaBileProdVarkenDevAdaptoruYuklenmez() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
                .withUserConfiguration(DevSmtpMailConfig.class)
                .withPropertyValues("spring.profiles.active=dev,prod", "ltz.auth.mail.adapter=dev-smtp")
                .run(context -> assertThat(context).hasNotFailed()
                        .doesNotHaveBean(DevSmtpVerificationMailAdapter.class));
    }

    /** SMTP ayarları eksikse dev adaptörü başlamaz. */
    @Test
    void eksikSmtpAyarlariylaDevAdaptoruBaslamaz() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
                .withUserConfiguration(MailDeliveryConfig.class, DevSmtpMailConfig.class)
                .withPropertyValues("spring.profiles.active=dev", "ltz.auth.mail.adapter=dev-smtp")
                .run(context -> assertThat(context).hasFailed());
    }
}
