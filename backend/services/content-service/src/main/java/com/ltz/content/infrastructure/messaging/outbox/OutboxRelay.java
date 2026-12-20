package com.ltz.content.infrastructure.messaging.outbox;

import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import com.ltz.content.application.port.EventDeliveryPort;

/**
 * Outbox relay'ini zamanlar: bekleyen olayları (haber bildirimleri → notification-service, raporlar → admin-service) periyodik
 * olarak {@link OutboxDispatcher}'a verir. Bean yalnız {@code ltz.content.outbox.relay.enabled=true} iken oluşur; özellik hiç
 * tanımlı değilse relay KAPALIDIR. Servisin {@code application.properties} dosyası özelliği varsayılan olarak açar
 * ({@code true}); kapatmak için {@code ltz.content.outbox.relay.enabled=false} (ortam değişkeni
 * {@code LTZ_CONTENT_OUTBOX_RELAY_ENABLED}). Kapalıyken olaylar PENDING bekler ve kaybolmaz. Açıkken de Auth istemci gizli
 * anahtarı tanımlı değilse hiçbir olay denenmez; token alınamayan çağrılar olayların deneme hakkını boşuna tüketirdi.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "ltz.content.outbox.relay", name = "enabled", havingValue = "true")
public class OutboxRelay {

	private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

	private final OutboxDispatcher dispatcher;
	private final EventDeliveryPort delivery;
	/** "Yapılandırılmamış" uyarısı her turda tekrarlanmasın diye bir kez yazılır; yapılandırma düzelince sıfırlanır. */
	private final AtomicBoolean warnedNotConfigured = new AtomicBoolean();

	public OutboxRelay(OutboxDispatcher dispatcher, EventDeliveryPort delivery) {
		this.dispatcher = dispatcher;
		this.delivery = delivery;
	}

	/**
	 * Bir relay turu: önceki tur bittikten {@code interval-ms} (varsayılan 5 sn) sonra çalışır. Teslim hedefi
	 * yapılandırılmamışsa tur boş geçer (olaylar PENDING kalır); aksi halde bir parti teslim edilir. Parti hatası
	 * zamanlayıcıyı durdurmaz.
	 */
	@Scheduled(fixedDelayString = "${ltz.content.outbox.relay.interval-ms:5000}")
	public void relay() {
		if (!delivery.isConfigured()) {
			if (warnedNotConfigured.compareAndSet(false, true)) {
				log.warn("Outbox relay is enabled but the Auth client secret is not configured; events stay PENDING.");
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
