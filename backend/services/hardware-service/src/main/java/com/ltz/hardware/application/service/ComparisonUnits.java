package com.ltz.hardware.application.service;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Map;

/**
 * Kaynak birimlerini ölçütün kanonik birimine çevirir (GHz→MHz, TB→GB, MB→GB, cm→mm).
 * Tablo dışı bir birim güvenilmez sayılır ve {@code null} döner; birim tahmin edilmez.
 */
final class ComparisonUnits {
    /** SI (1000 tabanlı) önek çarpanı; GHz→MHz ve TB→GB çevrimlerinde kullanılır, MB→GB için 0,001 yazılır. */
    private static final BigDecimal THOUSAND = BigDecimal.valueOf(1000);
    /** Kanonik birim → (kaynak birim → çarpan); anahtarlar küçük harflidir, birimsiz değer boş metindir. */
    private static final Map<String, Map<String, BigDecimal>> FACTORS = Map.of(
            "", Map.of("", BigDecimal.ONE),
            "mhz", Map.of("mhz", BigDecimal.ONE, "ghz", THOUSAND),
            "gb", Map.of("gb", BigDecimal.ONE, "tb", THOUSAND, "mb", new BigDecimal("0.001")),
            "w", Map.of("w", BigDecimal.ONE),
            "mm", Map.of("mm", BigDecimal.ONE, "cm", BigDecimal.TEN),
            "mt/s", Map.of("mt/s", BigDecimal.ONE),
            "ns", Map.of("ns", BigDecimal.ONE));

    private ComparisonUnits() { }

    /** Değeri kanonik birime çevirir; kaynak birim kanonik birimin tablosunda yoksa null döner (değer güvenilmez). */
    static BigDecimal convert(BigDecimal number, String from, String canonical) {
        var factor = FACTORS.getOrDefault(normalize(canonical), Map.of()).get(normalize(from));
        return factor == null ? null : number.multiply(factor);
    }

    /** Boşlukları kırpıp küçük harfe çevirir; null birim, birimsiz (boş metin) sayılır. */
    private static String normalize(String unit) {
        return unit == null ? "" : unit.strip().toLowerCase(Locale.ROOT);
    }
}
