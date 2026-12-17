package com.ltz.user.domain.enums;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PlayerTypeTest {

    @Test
    void allowsUpToFiveTypesPerProfile() {
        assertThat(PlayerType.exceedsLimit(5)).isFalse();
        assertThat(PlayerType.exceedsLimit(6)).isTrue();
    }
}
