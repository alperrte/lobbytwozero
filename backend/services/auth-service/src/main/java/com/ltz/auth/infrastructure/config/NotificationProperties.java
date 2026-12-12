package com.ltz.auth.infrastructure.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.hibernate.validator.constraints.time.DurationMax;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Güvenlik bildirimi kuyruğu ayarları. {@code maxAge}: teslim edilemeyen satırın (ve şifreli adresin) ömrü. */
@Validated
@ConfigurationProperties("ltz.auth.notifications")
public record NotificationProperties(
        boolean workerEnabled,
        @NotNull @DurationMin(millis = 100) Duration pollInterval,
        @Min(1) @Max(500) int batchSize,
        @NotNull @DurationMin(seconds = 10) Duration lease,
        @NotNull @DurationMin(seconds = 1) Duration initialBackoff,
        @NotNull @DurationMin(seconds = 1) Duration maxBackoff,
        @NotNull @DurationMin(hours = 1) @DurationMax(days = 30) Duration maxAge) {
}
