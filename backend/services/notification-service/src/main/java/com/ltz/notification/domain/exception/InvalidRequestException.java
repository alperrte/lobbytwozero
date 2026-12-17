package com.ltz.notification.domain.exception;

/** Kullanıcı isteği geçersiz (400); {@code code} istemcinin ayırt edebileceği sabit hata kodudur. */
public class InvalidRequestException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	/** Sabit hata kodları (docs/web-rules.md: liste sayfalama). */
	public enum Code {
		INVALID_PAGE_SIZE,
		INVALID_CURSOR,
		UNKNOWN_NOTIFICATION_TYPE
	}

	private final Code code;

	public InvalidRequestException(Code code) {
		this(code, null);
	}

	public InvalidRequestException(Code code, Throwable cause) {
		super("Request is not valid: " + code.name(), cause);
		this.code = code;
	}

	public Code getCode() {
		return code;
	}
}
