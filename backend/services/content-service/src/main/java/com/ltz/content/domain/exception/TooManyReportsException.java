package com.ltz.content.domain.exception;

/** Kullanıcı saatlik rapor sınırını aştı; {@code GlobalExceptionHandler} 429 ve bir saatlik {@code Retry-After} döner. */
public class TooManyReportsException extends RuntimeException {

	public TooManyReportsException() {
		super("Too many reports in a short time. Try again later.");
	}
}
