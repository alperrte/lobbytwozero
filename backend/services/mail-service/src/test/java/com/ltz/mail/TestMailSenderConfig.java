package com.ltz.mail;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Gerçek {@code SmtpMailSender} yerine kaydedici gönderici enjekte edilir; ağ bağlantısı kurulmaz. */
@TestConfiguration(proxyBeanMethods = false)
public class TestMailSenderConfig {

    /** Gerçek SMTP göndericisinin yerine kaydedici göndericiyi koyar. */
    @Bean
    @Primary
    RecordingMailSender recordingMailSender() {
        return new RecordingMailSender();
    }

    /** Gerçek Auth'a bağlanan çözücü yerine programlanabilir sahte çözücü. */
    @Bean
    @Primary
    StubRecipientResolver stubRecipientResolver() {
        return new StubRecipientResolver();
    }
}
