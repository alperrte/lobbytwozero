package com.ltz.content.domain.exception;

/** Saatlik rapor sınırı aşıldı (429). */
public class TooManyReportsException extends RuntimeException {

	public TooManyReportsException() {
		super("Too many reports in a short time. Try again later.");
	}
}
