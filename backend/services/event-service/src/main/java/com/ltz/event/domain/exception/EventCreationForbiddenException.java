package com.ltz.event.domain.exception;

/** Kimliği doğrulanmış kullanıcı etkinlik yönetmeye (oluşturmaya) yetkili bir role sahip değildir (403). */
public class EventCreationForbiddenException extends RuntimeException {

	public static final String DETAIL = "Access is denied.";

	private static final long serialVersionUID = 1L;

	public EventCreationForbiddenException() {
		super(DETAIL);
	}
}
