package com.ltz.content.domain.exception;

/** Kişi kendi haberini ya da yorumunu raporlayamaz; {@code GlobalExceptionHandler} 422 döner. */
public class OwnContentReportException extends RuntimeException {

	public OwnContentReportException() {
		super("You cannot report your own content.");
	}
}
