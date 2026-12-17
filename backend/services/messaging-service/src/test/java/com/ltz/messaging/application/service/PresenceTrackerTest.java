package com.ltz.messaging.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class PresenceTrackerTest {

    private Instant now = Instant.parse("2026-12-14T10:00:00Z");

    private final Clock clock = new Clock() {
        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    };

    @Test
    void aUserGoesOfflineAfterSilence() {
        PresenceTracker tracker = new PresenceTracker(clock);
        UUID user = UUID.randomUUID();
        assertThat(tracker.isOnline(user)).isFalse();

        tracker.seen(user);
        now = now.plus(Duration.ofSeconds(60));
        assertThat(tracker.isOnline(user)).isTrue();

        now = now.plus(Duration.ofSeconds(30));
        assertThat(tracker.isOnline(user)).isFalse();
        tracker.evictStale();
        assertThat(tracker.size()).isZero();
    }
}
