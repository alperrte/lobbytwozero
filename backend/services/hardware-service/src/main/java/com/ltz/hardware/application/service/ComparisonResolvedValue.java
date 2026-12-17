package com.ltz.hardware.application.service;

import java.math.BigDecimal;

/**
 * Bir ürünün bir ölçütteki çözülmüş değeri: güvenilir sayı/metin, eksik veya kaynak çelişkisi.
 * Sayılar sade biçime getirilir (sondaki sıfırlar atılır, üstel gösterim olmaz).
 */
record ComparisonResolvedValue(BigDecimal number, String text, boolean conflict) {
    private static final ComparisonResolvedValue ABSENT = new ComparisonResolvedValue(null, null, false);
    private static final ComparisonResolvedValue CONFLICTING = new ComparisonResolvedValue(null, null, true);

    static ComparisonResolvedValue absent() { return ABSENT; }

    static ComparisonResolvedValue conflicting() { return CONFLICTING; }

    static ComparisonResolvedValue ofNumber(BigDecimal number) {
        var plain = number.stripTrailingZeros();
        return new ComparisonResolvedValue(plain.scale() < 0 ? plain.setScale(0) : plain, null, false);
    }

    static ComparisonResolvedValue ofText(String text) {
        return new ComparisonResolvedValue(null, text, false);
    }

    boolean isMissing() { return number == null && text == null && !conflict; }
}
