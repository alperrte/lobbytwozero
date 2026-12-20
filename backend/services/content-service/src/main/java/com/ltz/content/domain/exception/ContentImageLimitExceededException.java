package com.ltz.content.domain.exception;

/**
 * İçerikte görsel sınırı ({@code ContentImage.MAX_IMAGES_PER_CONTENT}) dolu; yeni görsel eklenemez. Mesaj sınırı taşır;
 * {@code GlobalExceptionHandler} 409 döner.
 */
public class ContentImageLimitExceededException extends RuntimeException {

	public ContentImageLimitExceededException(int limit) {
		super("A content can have at most " + limit + " images.");
	}
}
