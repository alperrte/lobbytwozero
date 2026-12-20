package com.ltz.event.infrastructure.messaging.outbox;

import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import com.ltz.event.application.port.NotificationDeliveryPort;

/**
 * Outbox relay'ini zamanlar ({@code ltz.event.notifications.relay.enabled}). Auth istemci gizli anahtarı tanımlı
 * değilse hiçbir olay denenmez ve olaylar PENDING bekler; token alınamayan çağrılar deneme hakkını boşuna
 * tüketmez.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "ltz.event.notifications.relay", name = "enabled", havingValue = "true")
public class OutboxRelay {

	private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

	private final OutboxDispatcher dispatcher;
	private final NotificationDeliveryPort delivery;
	private final AtomicBoolean warnedNotConfigured = new AtomicBoolean();

	public OutboxRelay(OutboxDispatcher dispatcher, NotificationDeliveryPort delivery) {
		this.dispatcher = dispatcher;
		this.delivery = delivery;
	}

	/** Teslimat yapılandırılmışsa bekleyen olaylardan bir grubu gönderime alır. */
	@Scheduled(fixedDelayString = "${ltz.event.notifications.relay.interval-ms:5000}",
			initialDelayString = "${ltz.event.notifications.relay.interval-ms:5000}")
	public void relay() {
		if (!delivery.isConfigured()) {
			if (warnedNotConfigured.compareAndSet(false, true)) {
				log.warn("Outbox relay is enabled but the Auth client is not configured; events stay PENDING.");
			}
			return;
		}
		warnedNotConfigured.set(false);
		try {
			dispatcher.dispatchBatch();
		} catch (RuntimeException exception) {
			// Bir parti hatası zamanlayıcıyı durdurmaz; sonraki turda tekrar denenir.
			log.error("Outbox relay batch failed: {}", exception.getClass().getSimpleName());
		}
	}
}
