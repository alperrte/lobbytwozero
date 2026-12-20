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

	@Override
	public boolean isConfigured() {
		return notification.isConfigured() && admin.isConfigured();
	}

	@Override
	public void deliver(Envelope envelope) {
		if (ContentReportService.EVENT_CONTENT_REPORTED.equals(envelope.eventType())) {
			admin.deliver(envelope);
		} else {
			notification.deliver(envelope);
		}
	}
}
