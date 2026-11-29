package com.ltz.hardware.domain.exception;

/** Yüklenen görsel sunucu doğrulamasından geçemedi; mesajlar sabittir, kullanıcı girdisi içermez. */
public class HardwareInvalidImageException extends RuntimeException {
    public enum Reason {
        EMPTY("IMAGE_EMPTY", 400, "Görsel dosyası gönderilmedi."),
        UNSUPPORTED_TYPE("IMAGE_UNSUPPORTED_TYPE", 415, "Yalnızca JPEG ve PNG görseller desteklenir."),
        TOO_LARGE("IMAGE_TOO_LARGE", 413, "Görsel izin verilen boyutu aşıyor."),
        CORRUPT("IMAGE_CORRUPT", 422, "Yüklenen dosya geçerli bir görsel değil."),
        DIMENSIONS_EXCEEDED("IMAGE_DIMENSIONS_EXCEEDED", 422, "Görsel boyutları izin verilen sınırı aşıyor.");

        private final String code;
        private final int status;
        private final String message;

        Reason(String code, int status, String message) {
            this.code = code;
            this.status = status;
            this.message = message;
        }

        public String code() { return code; }

        public int status() { return status; }
    }

    private final Reason reason;

    public HardwareInvalidImageException(Reason reason) {
        this(reason, null);
    }

    public HardwareInvalidImageException(Reason reason, Throwable cause) {
        super(reason.message, cause);
        this.reason = reason;
    }

    public Reason getReason() { return reason; }
}
