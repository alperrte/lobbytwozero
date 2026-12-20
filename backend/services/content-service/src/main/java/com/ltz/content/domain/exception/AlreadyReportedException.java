package com.ltz.content.domain.exception;

/** Aynı kullanıcı aynı hedefi (haber ya da yorum) ikinci kez raporlamaya çalıştı; {@code GlobalExceptionHandler} 409 döner. */
public class AlreadyReportedException extends RuntimeException {

	public AlreadyReportedException() {
		super("You have already reported this item.");
	}
}
