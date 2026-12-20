package com.ltz.content.infrastructure.client;

import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import com.ltz.content.application.port.EventDeliveryPort;
import com.ltz.content.application.service.ContentReportService;

/**
 * Outbox olayını türüne göre alıcı servise yönlendirir: rapor ({@code ContentReported}) admin-service'e, haber etkileşim
 * bildirimleri ({@code NewsUpvoted}, {@code NewsCommented}) notification-service'e gider. Bilinmeyen tür outbox
 * dağıtıcısında önceden elenir.
 */
@Primary
@Component
public class RoutingEventDelivery implements EventDeliveryPort {

	private final NotificationEventClient notification;
	private final AdminEventClient admin;

	public RoutingEventDelivery(NotificationEventClient notification, AdminEventClient admin) {
		this.notification = notification;
		this.admin = admin;
	}

	/** İki alıcı da hazırsa true; ikisi aynı Auth istemcisini paylaştığından pratikte tek anahtara bağlıdır. */
	@Override
	public boolean isConfigured() {
		return notification.isConfigured() && admin.isConfigured();
	}

	/**
	 * Olay türüne göre alıcıyı seçer: rapor olayı admin-service'e, diğer her tür notification-service'e gider. Bilinmeyen
	 * türler buraya gelmeden {@code OutboxDispatcher} tarafından elenir.
	 */
	@Override
	public void deliver(Envelope envelope) {
		if (ContentReportService.EVENT_CONTENT_REPORTED.equals(envelope.eventType())) {
			admin.deliver(envelope);
		} else {
			notification.deliver(envelope);
		}
	}
}
