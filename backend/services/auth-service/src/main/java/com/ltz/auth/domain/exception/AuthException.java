package com.ltz.auth.domain.exception;

import java.time.Duration;
import java.util.Optional;

/** İş kuralı hatası. HTTP durumunu ve istemciye dönen kodu {@link AuthErrorCode} belirler. */
public class AuthException extends RuntimeException {

    private final AuthErrorCode errorCode;
    // Yalnız hız sınırında dolu olur; yanıtta Retry-After başlığına dönüşür.
    private final Duration retryAfter;

    /** Yalnız hata koduyla fırlatılır. */
    public AuthException(AuthErrorCode errorCode) {
        this(errorCode, (Duration) null);
    }

    /** Hız sınırında yeniden deneme süresiyle fırlatılır. */
    public AuthException(AuthErrorCode errorCode, Duration retryAfter) {
        this(errorCode, retryAfter, null);
    }

    /** Yeniden deneme süresi ve temizlenmiş nedenle fırlatılır. */
    public AuthException(AuthErrorCode errorCode, Duration retryAfter, RedactedCause cause) {
        super(errorCode.name(), cause);
        this.errorCode = errorCode;
        this.retryAfter = retryAfter;
    }

    /** Özgün hatayı zincire ekler; çağıran kişisel veri sızmaması için {@link RedactedCause} geçirir. */
    public AuthException(AuthErrorCode errorCode, Throwable cause) {
        super(errorCode.name(), cause);
        this.errorCode = errorCode;
        this.retryAfter = null;
    }

    /** İstemciye dönecek hata kodu. */
    public AuthErrorCode errorCode() {
        return errorCode;
    }

    /** Hız sınırında beklenmesi gereken süre; diğer hatalarda boş. */
    public Optional<Duration> retryAfter() {
        return Optional.ofNullable(retryAfter);
    }
}
