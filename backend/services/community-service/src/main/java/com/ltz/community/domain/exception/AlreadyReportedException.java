package com.ltz.community.domain.exception;

/** Kullanıcı aynı içeriği daha önce raporlamışsa fırlatılır; 409 ile yanıtlanır. */
public class AlreadyReportedException extends RuntimeException {

	public AlreadyReportedException() {
		super("You have already reported this content.");
	}
}
