package com.ltz.content.domain.exception;

/** Etkinlik yok, iptal edilmiş ya da sona ermiş; duyuru bu etkinliğe bağlanamaz. */
public class EventNotLinkableException extends RuntimeException {

	public EventNotLinkableException() {
		super("The event does not exist, is cancelled or has already ended.");
	}
}
