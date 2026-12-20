package com.ltz.auth.application.port;

/** E-posta teslim edilemedi. Doğrulama kodu dışında parola sıfırlama ve silme onayı e-postaları da bunu fırlatır. */
public class VerificationCodeDeliveryException extends RuntimeException {

    /** Açıklamayla oluşturur. */
    public VerificationCodeDeliveryException(String message) {
        super(message);
    }

    /** Açıklama ve asıl nedenle oluşturur. */
    public VerificationCodeDeliveryException(String message, Throwable cause) {
        super(message, cause);
    }
}
