package com.ltz.content.domain.exception;

/** Oy ve yorum yalnız yayımlanmış içerik için geçerlidir (409). */
public class InteractionNotAllowedException extends RuntimeException {

	public InteractionNotAllowedException() {
		super("Only published content accepts votes and comments.");
	}
}
