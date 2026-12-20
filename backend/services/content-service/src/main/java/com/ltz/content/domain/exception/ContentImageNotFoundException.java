package com.ltz.content.domain.exception;

/** Görsel yok ya da istenen içeriğe ait değil; {@code GlobalExceptionHandler} 404 döner. */
public class ContentImageNotFoundException extends RuntimeException {

	public ContentImageNotFoundException() {
		super("Content image not found.");
	}
}
