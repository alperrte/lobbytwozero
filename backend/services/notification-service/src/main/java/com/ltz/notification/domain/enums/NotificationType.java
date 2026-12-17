package com.ltz.notification.domain.enums;

import java.util.Arrays;
import java.util.Optional;

/**
 * Uygulama içi bildirim türleri. Her tür, istemcinin çevireceği bir başlık anahtarı taşır; metin sunucuda
 * oluşturulmaz. Yeni bir servis bildirim ürettiğinde türünü buraya ekler ve olayını çeviren bir
 * {@code InboundEventTranslator} yazar; alım, tekilleştirme, tercih ve okuma akışı ortaktır.
 */
public enum NotificationType {

	/** NOT-EVT-01: kayıtlı olunan etkinliğin başlamasına 3 saat (veya daha az) kaldı. */
	EVENT_REMINDER("notification.event.reminder"),
	/** NOT-EVT-02: kayıtlı olunan etkinlik iptal edildi. */
	EVENT_CANCELLED("notification.event.cancelled"),
	/** NOT-EVT-03: kayıtlı olunan etkinliğin bilgileri güncellendi. */
	EVENT_UPDATED("notification.event.updated");

	private final String titleKey;

	NotificationType(String titleKey) {
		this.titleKey = titleKey;
	}

	public String titleKey() {
		return titleKey;
	}

	public static Optional<NotificationType> parse(String value) {
		return Arrays.stream(values()).filter(type -> type.name().equals(value)).findFirst();
	}
}
