package com.ltz.content.domain.exception;

import com.ltz.content.domain.enums.ImageRejectionReason;

/**
 * Yüklenen görsel sunucu doğrulamasından geçemedi; mesajlar sabittir, kullanıcı girdisi içermez. Neden
 * {@link ImageRejectionReason} ile taşınır ve {@code GlobalExceptionHandler} nedene göre 400, 413, 415 ya da 422 döner.
 */
public class InvalidImageException extends RuntimeException {

	private final ImageRejectionReason reason;

	public InvalidImageException(ImageRejectionReason reason) {
		super(reason.getMessage());
		this.reason = reason;
	}

	public InvalidImageException(ImageRejectionReason reason, Throwable cause) {
		super(reason.getMessage(), cause);
		this.reason = reason;
	}

	public ImageRejectionReason getReason() {
		return reason;
	}
}
