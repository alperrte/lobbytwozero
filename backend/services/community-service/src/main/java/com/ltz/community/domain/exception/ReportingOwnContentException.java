package com.ltz.community.domain.exception;

/** Kullanıcı kendi içeriğini raporlamaya çalıştığında fırlatılır; 422 ile yanıtlanır. */
public class ReportingOwnContentException extends RuntimeException {

	public ReportingOwnContentException() {
		super("You cannot report your own content.");
	}
}
