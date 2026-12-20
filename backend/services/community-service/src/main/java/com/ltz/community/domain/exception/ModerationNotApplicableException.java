package com.ltz.community.domain.exception;

/** İstenen moderasyon işlemi içeriğin güncel durumuna uygulanamaz (ör. zaten gizli içeriği gizlemek). 409. */
public class ModerationNotApplicableException extends RuntimeException {

	public ModerationNotApplicableException() {
		super("The moderation action does not apply to the content's current state.");
	}
}
