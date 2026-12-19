package com.ltz.performance.domain.entity;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Girdiyi SHA-256 ile özetleyen yardımcı. Ham değeri saklamadan karşılaştırma yapmak için kullanılır: tekrar gönderimde
 * istek gövdesi uyuşmazlığı, hesap silme çiti anahtarı ve istemci adresi başına hız sınırı anahtarı.
 */
public final class PerformanceDigest {
    private PerformanceDigest() { }

    public static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 gerekli", e);
        }
    }
}
