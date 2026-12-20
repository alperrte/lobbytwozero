package com.ltz.content.domain.exception;

/**
 * Kullanıcı saatlik içerik oluşturma sınırını aştı (silinenler dahil sayılır; {@code ContentService}).
 * {@code GlobalExceptionHandler} 429 ve bir saatlik {@code Retry-After} ile döner.
 */
public class TooManyContentsException extends RuntimeException {

	public TooManyContentsException() {
		super("Too many contents created in a short time. Try again later.");
	}
}
