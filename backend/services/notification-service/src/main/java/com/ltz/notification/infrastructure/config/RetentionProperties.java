package com.ltz.notification.infrastructure.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotNull;

/** Saklama süreleri. {@code events}, üreticinin yeniden deneme süresinden (messaging: 7 gün) uzun olmalıdır. */
@Validated
@ConfigurationProperties("ltz.notification.retention")
public record RetentionProperties(@NotNull Duration notifications, @NotNull Duration events) {
}
