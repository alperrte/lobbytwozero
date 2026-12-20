package com.ltz.content.domain.exception;

/**
 * Aynı anda işlenen görsel sayısı sınırda ({@code ImageSanitizer}); bellek korunur, istemci yeniden dener.
 * {@code GlobalExceptionHandler} 503 ve {@code Retry-After} başlığıyla döner.
 */
public class ImageProcessingBusyException extends RuntimeException {

	public ImageProcessingBusyException() {
		super("Image processing is busy. Please retry shortly.");
	}
}
