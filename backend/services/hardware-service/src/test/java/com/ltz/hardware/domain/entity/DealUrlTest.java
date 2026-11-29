package com.ltz.hardware.domain.entity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class DealUrlTest {
    @Test
    void blankBecomesNullAndHttpsIsAccepted() {
        assertThat(DealUrl.clean("  ")).isNull();
        assertThat(DealUrl.clean(null)).isNull();
        assertThat(DealUrl.clean("https://shop.example.com/a?b=1")).isEqualTo("https://shop.example.com/a?b=1");
        assertThat(DealUrl.clean(" https://shop.example.com:443/offer ")).isEqualTo("https://shop.example.com:443/offer");
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://a.example.com", "ftp://a.example.com", "https://a.example.com#frag",
            "https://u@a.example.com", "https://10.0.0.1/", "https://[::1]/", "https://localhost/",
            "https://a.example.com:8080/", "https://nodot/", "https://a.internal/", "https://a.lan/",
            "https://shop.example.com/%", "https://a.LOCAL/"})
    void rejectsUnsafeTargets(String url) {
        assertThatIllegalArgumentException().isThrownBy(() -> DealUrl.clean(url));
    }
}
