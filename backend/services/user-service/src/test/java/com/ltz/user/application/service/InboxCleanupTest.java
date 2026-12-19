package com.ltz.user.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import com.ltz.user.IntegrationTestSupport;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Eski olay (inbox) kayıtlarının temizliğini gerçek veritabanında sınar. */
class InboxCleanupTest extends IntegrationTestSupport {

    @Autowired
    private InboxCleanupService cleanup;

    /** Yalnız saklama süresi dolan kayıtlar silinir. */
    @Test
    void yalnizSaklamaSuresiDolanOlayKayitlariSilinir() {
        UUID expired = insert(Duration.ofDays(31));
        UUID recent = insert(Duration.ofDays(29));

        assertThat(cleanup.purge()).isGreaterThanOrEqualTo(1);

        assertThat(exists(expired)).isFalse();
        assertThat(exists(recent)).isTrue();
    }

    /** Verilen yaşta bir olay kaydı ekler. */
    private UUID insert(Duration age) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into inbox_events (event_id, event_type, producer, processed_at) values (?, ?, ?, ?)",
                id, "UserRegistered", "auth-service", Timestamp.from(Instant.now().minus(age)));
        return id;
    }

    /** Olay kaydı duruyor mu. */
    private boolean exists(UUID id) {
        return jdbc.queryForObject("select count(*) from inbox_events where event_id = ?", Integer.class, id) == 1;
    }
}
