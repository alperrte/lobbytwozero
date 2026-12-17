package com.ltz.mail.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class SmtpPropertiesTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(1);

    @Test
    void ayarYokkenMailpitVarsayilanlariGecerlidir() {
        SmtpProperties properties = of(null, null, null);

        assertThat(properties.effectiveHost()).isEqualTo("mailpit");
        assertThat(properties.effectivePort()).isEqualTo(1025);
        assertThat(properties.effectiveSecurity()).isEqualTo(SmtpSecurity.NONE);
        assertThat(properties.effectiveFromAddress()).isEqualTo("no-reply@ltz.local");
        assertThat(properties.authenticated()).isFalse();
    }

    @Test
    void portGuvenlikTurundenTuretilir() {
        assertThat(of("smtp.example.test", null, null).effectivePort()).isEqualTo(587);
        assertThat(of("smtp.example.test", null, SmtpSecurity.SSL).effectivePort()).isEqualTo(465);
        assertThat(of("smtp.example.test", null, SmtpSecurity.NONE).effectivePort()).isEqualTo(1025);
        assertThat(of("smtp.example.test", 2525, SmtpSecurity.SSL).effectivePort()).isEqualTo(2525);
    }

    @Test
    void metinCiktisiParolayiGostermez() {
        SmtpProperties properties = new SmtpProperties("h", 25, "kullanici", "cok-gizli", null, null,
                TIMEOUT, TIMEOUT, TIMEOUT);

        assertThat(properties.toString()).doesNotContain("cok-gizli", "kullanici");
    }

    private static SmtpProperties of(String host, Integer port, SmtpSecurity security) {
        return new SmtpProperties(host, port, null, null, security, " ", TIMEOUT, TIMEOUT, TIMEOUT);
    }
}
