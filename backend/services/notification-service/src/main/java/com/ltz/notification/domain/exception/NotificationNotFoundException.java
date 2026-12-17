package com.ltz.notification.domain.exception;

/** Bildirim yok ya da çağıran kullanıcıya ait değil (404; başkasının bildiriminin varlığı sızdırılmaz). */
public class NotificationNotFoundException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public NotificationNotFoundException() {
		super("Notification not found.");
	}
}
