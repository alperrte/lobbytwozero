package com.ltz.notification.domain.exception;

/**
 * Gelen olay sözleşmeye uymuyor (400): üretici olay türüyle eşleşmiyor ya da yük geçersiz. Üretici bu olayı
 * değiştirmeden yeniden gönderse de sonuç değişmez; ayrıntı yanıta yazılır ama yük içeriği yazılmaz.
 */
public class InvalidInboundEventException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public InvalidInboundEventException(String message) {
		super(message);
	}
}
