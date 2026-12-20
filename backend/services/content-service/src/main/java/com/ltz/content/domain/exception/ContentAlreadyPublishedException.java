package com.ltz.content.domain.exception;

/** Zaten yayımlanmış içerik yeniden yayımlanmak istendi; {@code GlobalExceptionHandler} 409 döner. */
public class ContentAlreadyPublishedException extends RuntimeException {

	public ContentAlreadyPublishedException() {
		super("The content is already published.");
	}
}
