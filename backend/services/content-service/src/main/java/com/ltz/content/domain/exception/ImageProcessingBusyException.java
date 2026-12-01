package com.ltz.content.domain.exception;

/** Aynı anda işlenen görsel sayısı sınırda; bellek korunur, istemci yeniden dener. */
public class ImageProcessingBusyException extends RuntimeException {

	public ImageProcessingBusyException() {
		super("Image processing is busy. Please retry shortly.");
	}
}
