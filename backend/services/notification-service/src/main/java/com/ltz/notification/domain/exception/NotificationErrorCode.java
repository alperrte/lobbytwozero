package com.ltz.notification.domain.exception;

/** İstemciye dönen hata kodları; gönderilen değer yansıtılmaz. */
public enum NotificationErrorCode {
    INVALID_EVENT(400, "The event could not be read."),
    UNSUPPORTED_EVENT(422, "This event type or version is not supported."),
    INVALID_LIMIT(400, "The limit is out of range."),
    INVALID_CURSOR(400, "The cursor is not valid."),
    NOTIFICATION_NOT_FOUND(404, "The notification was not found.");

    private final int httpStatus;
    private final String detail;

    NotificationErrorCode(int httpStatus, String detail) {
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
