package com.ltz.content.domain.exception;

/**
 * Yayımlanmış içerik başkasına aittir ve çağıran onu yönetemez ({@code ContentAccess}). Yayımlanmamış içerikte varlığı
 * sızdırmamak için bunun yerine 404 verilir. {@code GlobalExceptionHandler} 403 döner.
 */
public class ContentAccessDeniedException extends RuntimeException {

	public ContentAccessDeniedException() {
		super("Only the owner of the content can perform this action.");
	}
}
