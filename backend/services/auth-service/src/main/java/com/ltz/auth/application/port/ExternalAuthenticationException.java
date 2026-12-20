package com.ltz.auth.application.port;

/** Sağlayıcı doğrulaması başarısız (imza, nonce, aud, erişilemezlik vb.). Ayrıntı istemciye verilmez. */
public class ExternalAuthenticationException extends RuntimeException {

    /** Log için kısa açıklamayla oluşturur. */
    public ExternalAuthenticationException(String message) {
        super(message);
    }

    /** Açıklama ve asıl nedenle oluşturur. */
    public ExternalAuthenticationException(String message, Throwable cause) {
        super(message, cause);
    }
}
