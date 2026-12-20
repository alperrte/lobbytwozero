package com.ltz.community.domain.exception;

/** Kullanıcının saatlik türlü içerik oluşturma sınırı aşıldığında fırlatılır; 429 ve {@code Retry-After} ile yanıtlanır. */
public class TooManyGameContentException extends RuntimeException {

	public TooManyGameContentException() {
		super("Too many game contents created in a short time. Try again later.");
	}
}
