package com.ltz.notification.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;

import org.junit.jupiter.api.Test;

/** Hatırlatmadaki kalan süre: yukarı yuvarlanır, 1–180 dakika aralığında kalır. */
class EventNotificationHandlerTest {

    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");

    @Test
    void remainingMinutesAreRoundedUpAndClamped() {
        assertEquals(180, EventNotificationHandler.minutesUntil(NOW, NOW.plusSeconds(3 * 3600)));
        assertEquals(180, EventNotificationHandler.minutesUntil(NOW, NOW.plusSeconds(5 * 3600)));
        assertEquals(80, EventNotificationHandler.minutesUntil(NOW, NOW.plusSeconds(79 * 60 + 1)));
        assertEquals(1, EventNotificationHandler.minutesUntil(NOW, NOW.plusSeconds(1)));
        assertEquals(1, EventNotificationHandler.minutesUntil(NOW, NOW.minusSeconds(30)));
    }
}
