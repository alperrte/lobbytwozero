package com.ltz.event.domain.exception;

/** Etkinliğin oylaması yoktur (404). */
public class PollNotFoundException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public PollNotFoundException() {
		super("This event has no poll.");
	}
}
