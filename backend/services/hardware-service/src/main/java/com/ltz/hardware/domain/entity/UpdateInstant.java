package com.ltz.hardware.domain.entity;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Varlıkların {@code updatedAt} değerini kesin artan tutar: saat ilerlemediyse önceki değere 1 mikrosaniye
 * eklenir. Sıralama ve iyimser kilit karşılaştırmaları aynı mikrosaniyeye düşen iki güncellemeyi ayırt eder.
 */
final class UpdateInstant {
    private UpdateInstant() { }

    /** Önceki değer null ise (yeni varlık) şu anı, değilse önceki değerden kesin büyük bir zamanı döner. */
    static Instant next(Instant previous) {
        var now = Instant.now();
        return previous != null && !now.isAfter(previous) ? previous.plus(1, ChronoUnit.MICROS) : now;
    }
}
