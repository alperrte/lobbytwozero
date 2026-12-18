package com.ltz.hardware.domain.entity;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.HexFormat;
import java.util.Locale;

/**
 * Yorum/fırsat metinleri için ortak temizleme ve özetleme. {@code <}, {@code >} ve
 * (satır sonu/sekme dışındaki) kontrol karakterleri reddedilir; satır sonları {@code \n}'e
 * çevrilir.
 */
public final class HardwareReviewText {
    private HardwareReviewText() { }

    /**
     * Metni NFKC ile normalleştirir, satır sonlarını {@code \n}'e çevirir ve kırpar. Boş/null metin,
     * sınır aşımı ve yasaklı karakter IllegalArgumentException fırlatır. Denetim ham girdide ve
     * normalleştirilmiş sonuçta ayrı ayrı yapılır; NFKC uzunluğu ve karakterleri değiştirebilir.
     */
    public static String clean(String value, int limit) {
        validate(value, limit);
        String result = Normalizer.normalize(value, Normalizer.Form.NFKC)
                .replace("\r\n", "\n").replace('\r', '\n').strip();
        validate(result, limit);
        return result;
    }

    /** Boş olmayan, sınırı aşmayan, {@code <}/{@code >} ve (satır sonu/sekme dışında) kontrol karakteri içermeyen metin. */
    private static void validate(String value, int limit) {
        if (value == null || value.isBlank() || value.length() > limit || value.codePoints().anyMatch(c ->
                c == '<' || c == '>' || (Character.isISOControl(c) && c != '\n' && c != '\r' && c != '\t'))) {
            throw new IllegalArgumentException("Geçersiz yorum metni");
        }
    }

    /**
     * Kopya yorum tespiti için parmak izi: küçük harfe çevrilmiş, boşlukları teke indirilmiş
     * metnin SHA-256 özeti (hex). Metin yorum gövdesi sınırıyla ({@link HardwareReview#BODY_MAX_LENGTH})
     * temizlenir.
     */
    public static String fingerprint(String body) {
        return hash(clean(body, HardwareReview.BODY_MAX_LENGTH).toLowerCase(Locale.ROOT).replaceAll("(?U)\\s+", " "));
    }

    /**
     * Metnin UTF-8 baytlarının SHA-256 özetini hex olarak döner. {@link HardwareSyncDigest#hash} ile aynı
     * özeti üretir.
     */
    public static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Gerekli hash algoritması kullanılamıyor", exception);
        }
    }
}
