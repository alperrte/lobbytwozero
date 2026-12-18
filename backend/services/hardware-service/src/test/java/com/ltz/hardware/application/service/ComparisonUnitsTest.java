package com.ltz.hardware.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Birim normalizasyonu: tablo dışı birim null döner, tahmin yapılmaz. */
class ComparisonUnitsTest {
    @Test
    void convertsKnownUnitsToTheCanonicalUnit() {
        assertThat(ComparisonUnits.convert(new BigDecimal("3.2"), "GHz", "MHz")).isEqualByComparingTo("3200");
        assertThat(ComparisonUnits.convert(new BigDecimal("2"), "tb", "GB")).isEqualByComparingTo("2000");
        assertThat(ComparisonUnits.convert(new BigDecimal("512"), "MB", "GB")).isEqualByComparingTo("0.512");
        assertThat(ComparisonUnits.convert(new BigDecimal("28"), "cm", "mm")).isEqualByComparingTo("280");
        assertThat(ComparisonUnits.convert(new BigDecimal("8"), null, "")).isEqualByComparingTo("8");
        assertThat(ComparisonUnits.convert(new BigDecimal("65"), " W ", "W")).isEqualByComparingTo("65");
        assertThat(ComparisonUnits.convert(new BigDecimal("3200"), "MT/s", "MT/s")).isEqualByComparingTo("3200");
        assertThat(ComparisonUnits.convert(new BigDecimal("10"), "ns", "ns")).isEqualByComparingTo("10");
    }

    @Test
    void unexpectedOrMissingUnitsAreUnreliable() {
        assertThat(ComparisonUnits.convert(BigDecimal.TEN, "W", "MHz")).isNull();
        assertThat(ComparisonUnits.convert(BigDecimal.TEN, "", "MHz")).isNull();
        assertThat(ComparisonUnits.convert(BigDecimal.TEN, null, "GB")).isNull();
        assertThat(ComparisonUnits.convert(BigDecimal.TEN, "MHz", "")).isNull();
        assertThat(ComparisonUnits.convert(BigDecimal.TEN, "MHz", "unknown")).isNull();
    }
}
