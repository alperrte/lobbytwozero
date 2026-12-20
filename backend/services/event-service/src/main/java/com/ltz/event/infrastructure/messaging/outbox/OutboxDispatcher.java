package com.ltz.event.infrastructure.messaging.outbox;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.ltz.event.application.port.NotificationDeliveryPort;
import com.ltz.event.application.port.NotificationDeliveryPort.Envelope;
import com.ltz.event.application.service.NotificationDeliveryGuard;
import com.ltz.event.infrastructure.messaging.outbox.OutboxStore.OutboxRecord;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Bekleyen outbox olaylarını bir parti halinde notification-service'e teslim eder.
 * <ul>
 *   <li>Başarılı olay SENT olur; teslim anında artık geçerli olmayan olay (bkz. {@link NotificationDeliveryGuard})
 *       gönderilmeden DISCARDED olur.</li>
 *   <li>Geçici hata (bağlantı, zaman aşımı, 5xx): üstel geri çekilmeyle (taban × 2^deneme, en çok 1 saat) yeniden
 *       denenir, {@code max-attempts} sonunda FAILED olur. Alıcı olayı reddederse (400) hemen FAILED olur.</li>
 *   <li>Servis token'ı alınamazsa (Auth kapalı ya da izin yok) deneme sayısı TÜKETİLMEZ: parti bırakılır ve relay
 *       {@code token-retry} süresi bekler. Notification veya Auth kapalıyken olay kaybolmaz.</li>
 * </ul>
 * Alıcı {@code eventId} ile tekilleştirdiğinden aynı olayın tekrar teslimi güvenlidir. Log'lara yük yazılmaz.
 */
@Component
public class OutboxDispatcher {

	private static final Logger log = LoggerFactory.getLogger(OutboxDispatcher.class);
	static final String PRODUCER = "event-service";
	private static final int MAX_BACKOFF_EXPONENT = 20;
	private static final Duration PURGE_INTERVAL = Duration.ofHours(1);
	private static final Duration MAX_BACKOFF = Duration.ofHours(1);
	private static final Duration CLOSED_RETENTION = Duration.ofDays(7);
	private static final TypeReference<Map<String, Object>> PAYLOAD_TYPE = new TypeReference<>() {
	};

	private final OutboxStore store;
	private final NotificationDeliveryPort delivery;
	private final NotificationDeliveryGuard guard;
	private final Clock clock;
	private final int batchSize;
	private final int maxAttempts;
	private final Duration baseBackoff;
	private final Duration lease;
	private final Duration tokenRetry;
	private final JsonMapper jsonMapper = JsonMapper.builder().build();
	private Instant pausedUntil = Instant.EPOCH;
	private Instant lastPurge = Instant.EPOCH;

	public OutboxDispatcher(OutboxStore store, NotificationDeliveryPort delivery, NotificationDeliveryGuard guard,
			Clock clock,
			@Value("${ltz.event.notifications.relay.batch-size:50}") int batchSize,
			@Value("${ltz.event.notifications.relay.max-attempts:30}") int maxAttempts,
			@Value("${ltz.event.notifications.relay.base-backoff-seconds:10}") long baseBackoffSeconds,
			@Value("${ltz.event.notifications.relay.lease-seconds:60}") long leaseSeconds,
			@Value("${ltz.event.notifications.relay.token-retry-seconds:60}") long tokenRetrySeconds) {
		this.store = store;
		this.delivery = delivery;
		this.guard = guard;
		this.clock = clock;
		this.batchSize = batchSize;
		this.maxAttempts = maxAttempts;
		this.baseBackoff = Duration.ofSeconds(baseBackoffSeconds);
		this.lease = Duration.ofSeconds(leaseSeconds);
		this.tokenRetry = Duration.ofSeconds(tokenRetrySeconds);
	}

	/** Bir parti işler; teslim edilen olay sayısını döndürür. */
	public synchronized int dispatchBatch() {
		Instant now = Instant.now(clock);
		if (now.isBefore(pausedUntil)) {
			return 0;
		}
		List<OutboxRecord> claimed = store.claimDue(now, batchSize, now.plus(lease));
		int delivered = 0;
		for (int index = 0; index < claimed.size(); index++) {
			Result result = deliverOne(claimed.get(index));
			if (result == Result.SENT) {
				delivered++;
			} else if (result == Result.UNAVAILABLE) {
				releaseRemaining(claimed.subList(index, claimed.size()), now.plus(tokenRetry));
				pausedUntil = now.plus(tokenRetry);
				break;
			}
		}
		purgeOldEvents(now);
		return delivered;
	}

	/** Gönderimden önce alıcıları doğrular. Kalıcı ret ve geçici hatalarda farklı yeniden deneme kararları verir. */
	private Result deliverOne(OutboxRecord event) {
		Instant now = Instant.now(clock);
		try {
			Optional<Map<String, Object>> payload = guard.prepare(event.eventType(), payload(event), now);
			if (payload.isEmpty()) {
				store.markDiscarded(event.id(), now);
				return Result.DISCARDED;
			}
			delivery.deliver(new Envelope(event.id(), event.eventType(), event.eventVersion(), event.occurredAt(),
					PRODUCER, event.aggregateId(), payload.get()));
			store.markSent(event.id(), now);
			return Result.SENT;
		} catch (NotificationDeliveryPort.UnavailableException _) {
			log.warn("Outbox delivery deferred: service token for notification-service is not available");
			return Result.UNAVAILABLE;
		} catch (RuntimeException exception) {
			int attempts = event.attempts() + 1;
			boolean giveUp = attempts >= maxAttempts || exception instanceof NotificationDeliveryPort.RejectedException
					|| exception instanceof InvalidPayloadException;
			store.markFailedAttempt(event.id(), attempts, giveUp ? null : now.plus(backoff(attempts)));
			log.warn("Outbox event {} ({}) delivery failed on attempt {}: {}", event.id(), event.eventType(), attempts,
					exception.getClass().getSimpleName());
			return Result.FAILED;
		}
	}

	/** Token alınamadığında gönderilmeyen kayıtları deneme haklarını tüketmeden sonraki tura bırakır. */
	private void releaseRemaining(List<OutboxRecord> remaining, Instant nextAttemptAt) {
		for (OutboxRecord event : remaining) {
			store.release(event.id(), nextAttemptAt);
		}
	}

	/** Kayıtlı JSON yükünü çözer. Bozuk yükü tekrar denenmeyecek hata olarak işaretler. */
	private Map<String, Object> payload(OutboxRecord event) {
		try {
			return jsonMapper.readValue(event.payloadJson(), PAYLOAD_TYPE);
		} catch (JacksonException exception) {
			throw new InvalidPayloadException(exception);
		}
	}

	/** İlk denemeden sonra beklemeyi üstel artırır. Çarpanı ve toplam süreyi ayrı ayrı sınırlar. */
	private Duration backoff(int attempts) {
		long factor = 1L << Math.min(attempts - 1, MAX_BACKOFF_EXPONENT);
		Duration delay = baseBackoff.multipliedBy(factor);
		return delay.compareTo(MAX_BACKOFF) > 0 ? MAX_BACKOFF : delay;
	}

	/** Saatte en çok bir kez, kapanmış eski olayları temizler. */
	private void purgeOldEvents(Instant now) {
		if (Duration.between(lastPurge, now).compareTo(PURGE_INTERVAL) < 0) {
			return;
		}
		lastPurge = now;
		int purged = store.purgeClosedBefore(now.minus(CLOSED_RETENTION));
		if (purged > 0) {
			log.info("Purged {} closed outbox events", purged);
		}
	}

	private enum Result {
		SENT,
		DISCARDED,
		FAILED,
		UNAVAILABLE
	}

	/** Outbox yükü JSON değil; yeniden denemek işe yaramaz. */
	static final class InvalidPayloadException extends RuntimeException {

		private static final long serialVersionUID = 1L;

		InvalidPayloadException(Throwable cause) {
			super("Outbox payload is not valid JSON", cause);
		}
	}
}
