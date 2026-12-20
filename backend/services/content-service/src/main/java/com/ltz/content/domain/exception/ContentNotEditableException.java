package com.ltz.content.domain.exception;

/**
 * İçerik mevcut durumunda değiştirilemez ya da silinemez: yalnız taslak ve yayımlanmış içerik düzenlenir; moderatörce
 * kaldırılmış (REMOVED) ve arşivlenmiş içerik düzenlenemez, kaldırılmış içerik silinemez. {@code GlobalExceptionHandler}
 * 409 döner.
 */
public class ContentNotEditableException extends RuntimeException {

	public ContentNotEditableException() {
		super("Content cannot be modified in its current state.");
	}
}
