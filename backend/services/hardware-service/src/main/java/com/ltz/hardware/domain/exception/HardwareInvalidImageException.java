package com.ltz.hardware.domain.exception;

import com.ltz.hardware.domain.enums.HardwareInvalidImageReason;

/**
 * Yüklenen görsel sunucu doğrulamasından geçemedi; mesajlar sabittir, kullanıcı girdisi içermez.
 */
public class HardwareInvalidImageException extends RuntimeException {
    private final HardwareInvalidImageReason reason;

    public HardwareInvalidImageException(HardwareInvalidImageReason reason) {
        this(reason, null);
    }

    public HardwareInvalidImageException(HardwareInvalidImageReason reason, Throwable cause) {
        super(reason.message(), cause);
        this.reason = reason;
    }

    public HardwareInvalidImageReason getReason() { return reason; }
}
