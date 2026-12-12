package com.ltz.user.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class InboxPropertiesTest {

    @Test
    void birGundenKisaSaklamaSuresiReddedilir() {
        assertThatThrownBy(() -> new InboxProperties(Duration.ofHours(23)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(new InboxProperties(Duration.ofDays(1)).retention()).isEqualTo(Duration.ofDays(1));
    }
}
