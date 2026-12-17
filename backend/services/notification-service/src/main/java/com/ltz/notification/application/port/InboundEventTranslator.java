package com.ltz.notification.application.port;

import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * Bir üretici servisin olaylarını bildirime çeviren eklenti noktası. Alım, imza/kapsam doğrulaması, tekilleştirme,
 * tercih filtresi ve kalıcılık ortaktır ({@code InboundEventService}); çevirici yalnız kendi sözleşmesinin yükünü
 * okur. Yeni bir servis bildirim üretmek istediğinde yalnız yeni bir çevirici bileşeni ekler.
 */
public interface InboundEventTranslator {

	/** Bu olayları yayınlayabilecek tek üretici (servis token'ındaki {@code svc:<producer>} ile eşleşir). */
	String producer();

	/** Desteklenen olay türleri ve her birinin desteklenen sürümü. */
	Set<String> eventTypes();

	/** Bu sürüm anlaşılıyor mu; anlaşılmayan sürüm alınmış sayılmaz (422), üretici yeniden dener. */
	boolean supportsVersion(String eventType, int eventVersion);

	/**
	 * Olayı alıcı başına bildirimlere çevirir. Yük geçersizse {@code InvalidInboundEventException} fırlatır; olay artık
	 * anlamsızsa (ör. başlamış etkinliğin hatırlatması) boş liste döner.
	 */
	List<NotificationDraft> translate(InboundEvent event, Instant now);
}
