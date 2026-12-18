package com.ltz.hardware.domain.entity;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Marka ve genel model benzersizliğinde ortak kullanılan kanonik metin temizleme/normalleştirme.
 */
public final class CatalogText {
    private static final String INVALID_TEXT = "Geçersiz katalog metni";

    private CatalogText() { }

    /**
     * Metni NFKC ile normalleştirir, her tür boşluk dizisini tek boşluğa indirir ve kırpar.
     * null, boş (kırpma sonrası), sınır aşımı, kontrol karakteri veya {@code <}/{@code >} içeren
     * metin için IllegalArgumentException fırlatır.
     *
     * <p>Denetim iki kez yapılır: ham girdide (aşırı uzun girdi normalleştirilmeden erken reddedilir)
     * ve normalleştirilmiş sonuçta (NFKC uzunluğu ve karakterleri değiştirebildiğinden sınır ve
     * yasaklı karakter denetimi yeniden uygulanır).
     */
    public static String clean(String value, int limit) {
        if (value == null || value.length() > limit
                || value.codePoints().anyMatch(c -> Character.isISOControl(c) || c == '<' || c == '>')) {
            throw new IllegalArgumentException(INVALID_TEXT);
        }
        String cleaned = Normalizer.normalize(value, Normalizer.Form.NFKC).replaceAll("\\p{Z}+", " ").strip();
        if (cleaned.isBlank() || cleaned.length() > limit
                || cleaned.codePoints().anyMatch(c -> Character.isISOControl(c) || c == '<' || c == '>')) {
            throw new IllegalArgumentException(INVALID_TEXT);
        }
        return cleaned;
    }

    /**
     * {@link #clean} sonucunun {@code Locale.ROOT} ile küçük harfli hâli; benzersizlik için
     * kullanılan {@code normalized_*} kolonlarını besler. Küçük harfe çevirme bazı karakterlerde
     * uzunluğu artırabildiğinden sınır sonuç üzerinde yeniden denetlenir.
     */
    public static String normalize(String value, int limit) {
        String normalized = clean(value, limit).toLowerCase(Locale.ROOT);
        if (normalized.length() > limit) throw new IllegalArgumentException(INVALID_TEXT);
        return normalized;
    }
}
