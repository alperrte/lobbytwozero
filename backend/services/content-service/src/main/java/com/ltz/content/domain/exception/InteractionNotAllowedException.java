package com.ltz.content.domain.exception;

/** Oy, yorum ve rapor yalnız yayımlanmış içerik için geçerlidir; {@code GlobalExceptionHandler} 409 döner. */
public class InteractionNotAllowedException extends RuntimeException {

	public InteractionNotAllowedException() {
		super("Only published content accepts votes and comments.");
	}
}
