package com.ltz.user.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.Test;

/** Inbox saklama süresi ayarının doğrulamasını sınar. */
class InboxPropertiesTest {

    /** Bir günden kısa saklama süresi reddedilir. */
    @Test
    void birGundenKisaSaklamaSuresiReddedilir() {
        Duration birGundenKisa = Duration.ofHours(23);
        assertThatThrownBy(() -> new InboxProperties(birGundenKisa))
                .isInstanceOf(IllegalStateException.class);
        assertThat(new InboxProperties(Duration.ofDays(1)).retention()).isEqualTo(Duration.ofDays(1));
    }
}
