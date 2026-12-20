package com.ltz.social.infrastructure.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** user-service yansıması geçmiş aktarımı (tek seferlik, varsayılan kapalı). */
@Validated
@ConfigurationProperties("ltz.social.projection-backfill")
public record ProjectionBackfillProperties(
        /** Açılışta aktarım çalışsın mı. */
        boolean enabled,
        /** Bir seferde okunan ilişki sayısı. */
        @DefaultValue("200") @Min(1) @Max(1000) int batchSize,
        /** Auth ya da User hazır değilken yapılacak en fazla deneme (ilk deneme dahil). */
        @DefaultValue("20") @Min(1) @Max(100) int maxAttempts,
        /** İlk yeniden denemeden önceki bekleyiş; her denemede ikiye katlanır. */
        @DefaultValue("PT5S") @NotNull Duration initialBackoff,
        /** İki deneme arasındaki en uzun bekleyiş. */
        @DefaultValue("PT5M") @NotNull Duration maxBackoff) {
}
