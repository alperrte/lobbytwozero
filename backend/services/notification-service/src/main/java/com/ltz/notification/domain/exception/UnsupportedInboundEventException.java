package com.ltz.notification.domain.exception;

/**
 * Olay türü ya da sürümü için çevirici yok (422). Olay başarıyla alınmış sayılmaz ve inbox'a yazılmaz: üretici
 * relay'i onu "gönderildi" diye kapatmaz, kendi kuralıyla yeniden dener ve sonunda saklanan bir hata kaydına
 * çevirir. Çevirici eklendiğinde aynı olay yeniden gönderilerek işlenebilir; sessizce kaybolmaz.
 */
public class UnsupportedInboundEventException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public UnsupportedInboundEventException(String message) {
		super(message);
	}
}
