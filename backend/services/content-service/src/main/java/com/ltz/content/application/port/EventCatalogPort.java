package com.ltz.content.application.port;

import java.util.UUID;

/** Etkinliklerin sahibi event-service'tir; content yalnız bağlanabilirliği sorar. */
public interface EventCatalogPort {

	/**
	 * Etkinlik var, iptal ya da tamamlanmış değil ve bitiş zamanı gelmemişse true. Servis doğrulanamazsa
	 * {@link com.ltz.content.domain.exception.EventCatalogUnavailableException}.
	 */
	boolean isLinkable(UUID eventId);
}
