package com.ltz.content.domain.exception;

/** İşlem yalnız yayımlanmış içerik için geçerlidir (şu an yalnız öne çıkarma); {@code GlobalExceptionHandler} 409 döner. */
public class ContentNotPublishedException extends RuntimeException {

	public ContentNotPublishedException() {
		super("Only published content can be featured.");
	}
}
