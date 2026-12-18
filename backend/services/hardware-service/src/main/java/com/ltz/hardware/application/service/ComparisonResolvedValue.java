package com.ltz.hardware.application.service;

import java.math.BigDecimal;

/**
 * Bir ürünün bir ölçütteki çözülmüş değeri: güvenilir sayı/metin, eksik veya kaynak çelişkisi.
 * Sayılar sade biçime getirilir (sondaki sıfırlar atılır, üstel gösterim olmaz).
 */
record ComparisonResolvedValue(BigDecimal number, String text, boolean conflict) {
    private static final ComparisonResolvedValue ABSENT = new ComparisonResolvedValue(null, null, false);
    private static final ComparisonResolvedValue CONFLICTING = new ComparisonResolvedValue(null, null, true);

    /** Güvenilir değer yok (veri eksik). */
    static ComparisonResolvedValue absent() { return ABSENT; }

    /** Kaynaklar birbiriyle çelişiyor; değer güvenilmez ve eksikten ayrı raporlanır. */
    static ComparisonResolvedValue conflicting() { return CONFLICTING; }

    /** Sondaki sıfırları atar ve negatif ölçekli (1E+3 gibi) gösterimi düz tam sayıya çevirir. */
    static ComparisonResolvedValue ofNumber(BigDecimal number) {
        var plain = number.stripTrailingZeros();
        return new ComparisonResolvedValue(plain.scale() < 0 ? plain.setScale(0) : plain, null, false);
    }

    static ComparisonResolvedValue ofText(String text) {
        return new ComparisonResolvedValue(null, text, false);
    }

    /** Ne değer ne çelişki var; yani ölçüt için hiç güvenilir veri yok. */
    boolean isMissing() { return number == null && text == null && !conflict; }
}
