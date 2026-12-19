package com.ltz.performance.api.controller;

import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Kişisel veri taşıyan yanıtların {@code Cache-Control: no-store, private} ile dönmesini tek yerde toplar;
 * bir uç noktanın başlığı unutup paylaşılan önbelleğe veri bırakması önlenir.
 */
final class PerformanceControllerSupport {
    /** Servisler arası ({@code /internal}) yanıtlarda kullanılan önbellek yasağı başlık değeri. */
    static final String NO_STORE = "private, no-store";

    private PerformanceControllerSupport() { }

    /**
     * Servis token'ının beklenen servise ait olduğunu ve istenen hesaba bağlandığını doğrular. Yalnız servis kimliği
     * yetmez: aksi halde yetkili bir servis, başka bir hesabın verisini kimlik tahmin ederek okuyabilirdi (IDOR).
     */
    static void requireBinding(Jwt jwt, String subject, UUID accountId) {
        if (jwt == null || !subject.equals(jwt.getSubject())
                || !accountId.toString().equals(jwt.getClaims().get("account_id"))) {
            throw new AccessDeniedException("Account binding required");
        }
    }

    /** Kişisel veri içeren yanıtlar önbelleğe alınmaz. */
    static <T> ResponseEntity<T> privateResponse(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate()).body(body);
    }

    static <T> ResponseEntity<T> createdResponse(T body) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore().cachePrivate()).body(body);
    }

    static ResponseEntity<Void> noContent() {
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore().cachePrivate()).build();
    }
}
