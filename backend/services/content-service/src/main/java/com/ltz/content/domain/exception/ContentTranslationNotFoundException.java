package com.ltz.content.domain.exception;

/** Silinmek istenen dilde çeviri yok; {@code GlobalExceptionHandler} 404 döner. */
public class ContentTranslationNotFoundException extends RuntimeException {

	public ContentTranslationNotFoundException() {
		super("Content translation not found.");
	}
}
