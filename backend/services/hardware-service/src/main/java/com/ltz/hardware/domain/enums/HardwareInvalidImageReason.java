package com.ltz.hardware.domain.enums;

/** Görsel reddinin kararlı hata kodu, HTTP durumu ve sabit (kullanıcı girdisi içermeyen) mesajı. */
public enum HardwareInvalidImageReason {
    REJECTED("IMAGE_REJECTED", 422, "Görsel içerik kurallarına uymuyor."),
    UNAVAILABLE("IMAGE_MODERATION_UNAVAILABLE", 503, "Görsel şu anda denetlenemiyor."),
    EMPTY("IMAGE_EMPTY", 400, "Görsel dosyası gönderilmedi."),
    UNSUPPORTED_TYPE("IMAGE_UNSUPPORTED_TYPE", 415, "Yalnızca JPEG ve PNG görseller desteklenir."),
    TOO_LARGE("IMAGE_TOO_LARGE", 413, "Görsel izin verilen boyutu aşıyor."),
    CORRUPT("IMAGE_CORRUPT", 422, "Yüklenen dosya geçerli bir görsel değil."),
    DIMENSIONS_EXCEEDED("IMAGE_DIMENSIONS_EXCEEDED", 422, "Görsel boyutları izin verilen sınırı aşıyor.");

    private final String code;
    private final int status;
    private final String message;

    HardwareInvalidImageReason(String code, int status, String message) {
        this.code = code;
        this.status = status;
        this.message = message;
    }

    public String code() { return code; }

    public int status() { return status; }

    public String message() { return message; }
}
