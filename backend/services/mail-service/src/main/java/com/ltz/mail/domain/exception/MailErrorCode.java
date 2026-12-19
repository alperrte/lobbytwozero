package com.ltz.mail.domain.exception;

/** Mail iç API'sinin istemciye dönen hata sözleşmesi (HTTP durumu + kod + güvenli açıklama). */
public enum MailErrorCode {
    INVALID_LINK(400, "The link is not allowed."),
    INVALID_OCCURRED_AT(400, "The occurredAt value is not acceptable."),
    INVALID_CONTENT(400, "The notice content is not acceptable."),
    RATE_LIMITED(429, "Too many notices for this caller or account. Retry later."),
    PLATFORM_NOT_CONFIGURED(503, "The notice gateway is not configured."),
    IDEMPOTENCY_CONFLICT(409, "The idempotency key was already used with a different request."),
    TEMPORARILY_UNAVAILABLE(503, "The mail request could not be recorded. Retry shortly.");

    private final int httpStatus;
    private final String detail;

    /** Her hata kodunu HTTP durumu ve istemciye gösterilecek açıklamayla eşler. */
    MailErrorCode(int httpStatus, String detail) {
        this.httpStatus = httpStatus;
        this.detail = detail;
    }

    /** Yanıtta kullanılacak HTTP durum kodu. */
    public int httpStatus() {
        return httpStatus;
    }

    /** Yanıtta kullanılacak, kişisel veri içermeyen açıklama. */
    public String detail() {
        return detail;
    }
}
