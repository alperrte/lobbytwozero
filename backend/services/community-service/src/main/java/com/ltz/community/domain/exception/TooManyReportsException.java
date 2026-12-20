package com.ltz.community.domain.exception;

/** Kullanıcının saatlik rapor sınırı aşıldığında fırlatılır; 429 ve {@code Retry-After} ile yanıtlanır. */
public class TooManyReportsException extends RuntimeException {

	public TooManyReportsException() {
		super("Too many reports in a short time. Try again later.");
	}
}
