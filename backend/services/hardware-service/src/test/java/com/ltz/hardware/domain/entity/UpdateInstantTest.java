package com.ltz.hardware.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** updatedAt her güncellemede kesin artar; saat geride kalsa bile 1 mikrosaniye eklenir. */
class UpdateInstantTest {
    @Test
    void newEntityGetsCurrentTime() {
        var before = Instant.now();
        assertThat(UpdateInstant.next(null)).isBetween(before, Instant.now());
    }

    @Test
    void pastValueIsReplacedByCurrentTime() {
        var before = Instant.now();
        assertThat(UpdateInstant.next(before.minus(Duration.ofHours(1)))).isBetween(before, Instant.now());
    }

    @Test
    void futureValueGrowsByOneMicrosecond() {
        var future = Instant.now().plus(Duration.ofHours(1));
        assertThat(UpdateInstant.next(future)).isEqualTo(future.plusNanos(1000));
    }
}
