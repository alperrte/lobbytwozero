package com.ltz.admin.domain.exception;

/** Kodlu iş kuralı hatası; {@code GlobalExceptionHandler} ProblemDetail'e çevirir. */
public class AdminException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final AdminErrorCode errorCode;

    public AdminException(AdminErrorCode errorCode) {
        super(errorCode.name());
        this.errorCode = errorCode;
    }

    public AdminException(AdminErrorCode errorCode, Throwable cause) {
        super(errorCode.name(), cause);
        this.errorCode = errorCode;
    }

    public AdminErrorCode errorCode() {
        return errorCode;
    }
}
