package com.ltz.user.domain.exception;

/** Beklenen iş hatası; HTTP durumu ve istemciye dönen metin {@link UserErrorCode} içindedir. */
public class UserException extends RuntimeException {

    private final UserErrorCode errorCode;

    /** Verilen koda ait hatayı oluşturur. */
    public UserException(UserErrorCode errorCode, Throwable cause) {
        super(errorCode.name(), cause);
        this.errorCode = errorCode;
    }

    public UserException(UserErrorCode errorCode) {
        super(errorCode.name());
        this.errorCode = errorCode;
    }

    /** Hatanın kodu. */
    public UserErrorCode errorCode() {
        return errorCode;
    }
}
