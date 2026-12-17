package com.ltz.notification.domain.exception;

/** Kodlu iş kuralı hatası; {@code GlobalExceptionHandler} ProblemDetail'e çevirir. */
public class NotificationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final NotificationErrorCode errorCode;

    public NotificationException(NotificationErrorCode errorCode) {
        super(errorCode.name());
        this.errorCode = errorCode;
    }

    public NotificationException(NotificationErrorCode errorCode, Throwable cause) {
        super(errorCode.name(), cause);
        this.errorCode = errorCode;
    }

    public NotificationErrorCode errorCode() {
        return errorCode;
    }
}
