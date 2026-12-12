package com.ltz.game.infrastructure.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

/** GAME-26 koordinasyon ayarları: güvenli varsayılanlar, zorunlu katılımcılar ve adres çözümü. */
class GameIdentityCoordinationPropertiesTest {
    private static final List<String> REQUIRED = List.of("library-service", "review-service", "community-service", "content-service", "event-service", "lfp-service", "performance-service");

    private static GameIdentityCoordinationProperties bind(Map<String, String> source) {
        return new Binder(new MapConfigurationPropertySource(source)).bindOrCreate("ltz.game.identity.coordination",
                GameIdentityCoordinationProperties.class);
    }

    @Test void defaultsAreClosedWithAllRequiredParticipants() {
        GameIdentityCoordinationProperties properties = bind(Map.of());
        assertFalse(properties.enabled(), "Koordinasyon varsayılan olarak kapalıdır.");
        assertEquals(REQUIRED, properties.participants());
        assertTrue(properties.worker());
        assertEquals(Duration.ofMinutes(2), properties.staleAfter());
    }

    @Test void enablingWithoutEveryRequiredParticipantIsRejectedAtStartup() {
        for (String missing : REQUIRED) {
            List<String> reduced = REQUIRED.stream().filter(name -> !name.equals(missing)).toList();
            Map<String, String> source = Map.of("ltz.game.identity.coordination.enabled", "true",
                    "ltz.game.identity.coordination.participants", String.join(",", reduced));
            assertThrows(RuntimeException.class, () -> bind(source), "Eksik katılımcı: " + missing);
        }
        Map<String, String> emptyParticipants = Map.of("ltz.game.identity.coordination.enabled", "true",
                "ltz.game.identity.coordination.participants", "");
        assertThrows(RuntimeException.class, () -> bind(emptyParticipants));
    }

    @Test void additionalParticipantsAreAllowedWhenRequiredOnesRemain() {
        GameIdentityCoordinationProperties properties = bind(Map.of("ltz.game.identity.coordination.enabled", "true",
                "ltz.game.identity.coordination.participants", String.join(",", REQUIRED) + ",extra-service"));
        assertTrue(properties.enabled());
        assertEquals(8, properties.participants().size());
    }

    @Test void invalidParticipantNamesAndBatchSizesAreRejected() {
        Map<String, String> badName = Map.of("ltz.game.identity.coordination.participants", "Library_Service");
        Map<String, String> zeroBatch = Map.of("ltz.game.identity.coordination.batch-size", "0");
        Map<String, String> hugeBatch = Map.of("ltz.game.identity.coordination.batch-size", "101");
        assertThrows(RuntimeException.class, () -> bind(badName));
        assertThrows(RuntimeException.class, () -> bind(zeroBatch));
        assertThrows(RuntimeException.class, () -> bind(hugeBatch));
    }

    @Test void participantUrlsComeFromConfigurationAndFallBackToTheInternalServiceName() {
        GameIdentityCoordinationProperties properties = bind(Map.of(
                "ltz.game.identity.coordination.urls.library-service", "http://library.internal:9000",
                "ltz.game.identity.coordination.urls.review-service", ""));
        assertEquals("http://library.internal:9000", properties.urlOf("library-service"));
        assertEquals("http://review-service:8080", properties.urlOf("review-service"), "Boş değer varsayılana düşer.");
        assertEquals("http://content-service:8080", properties.urlOf("content-service"));
    }
}
