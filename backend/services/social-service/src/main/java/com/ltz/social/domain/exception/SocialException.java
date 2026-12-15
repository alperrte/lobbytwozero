package com.ltz.social.domain.exception;

/** İş kuralı ihlali; {@code GlobalExceptionHandler} bunu hata koduna göre HTTP yanıtına çevirir. */
public class SocialException extends RuntimeException {

    private final SocialErrorCode errorCode;

    public SocialException(SocialErrorCode errorCode) {
        super(errorCode.name());
        this.errorCode = errorCode;
    }

    public SocialErrorCode errorCode() {
        return errorCode;
    }
}
