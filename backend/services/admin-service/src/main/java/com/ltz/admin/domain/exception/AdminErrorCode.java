package com.ltz.admin.domain.exception;

/** İstemciye dönen hata kodları; gönderilen değer yansıtılmaz. */
public enum AdminErrorCode {
    INVALID_EVENT(400, "The event could not be read."),
    UNSUPPORTED_EVENT(422, "This event type or version is not supported.");

    private final int httpStatus;
    private final String detail;

    AdminErrorCode(int httpStatus, String detail) {
        this.httpStatus = httpStatus;
        this.detail = detail;
    }

    public int httpStatus() {
        return httpStatus;
    }

    public String detail() {
        return detail;
    }
}
