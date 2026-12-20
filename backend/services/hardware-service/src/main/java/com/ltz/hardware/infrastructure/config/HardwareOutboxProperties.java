package com.ltz.hardware.infrastructure.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Outbox teslim ayarları; tur aralığı ({@code ltz.hardware.outbox.delay}) zamanlayıcıda okunur. */
@ConfigurationProperties("ltz.hardware.outbox")
public record HardwareOutboxProperties(@DefaultValue("20") int batchSize, @DefaultValue("12") int maxAttempts,
        @DefaultValue("PT5S") Duration backoff, @DefaultValue("PT60S") Duration lease) {
    public HardwareOutboxProperties {
        if (batchSize < 1 || maxAttempts < 1 || !backoff.isPositive() || !lease.isPositive()) {
            throw new IllegalArgumentException("Geçersiz outbox ayarı");
        }
    }
}
