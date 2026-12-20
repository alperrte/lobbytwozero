package com.ltz.content.domain.exception;

/** Bu hedefi zaten raporladın (409). */
public class AlreadyReportedException extends RuntimeException {

	public AlreadyReportedException() {
		super("You have already reported this item.");
	}
}
