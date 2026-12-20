package com.ltz.content;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.ltz.content.application.port.EventDeliveryPort;
import com.ltz.content.application.port.EventDeliveryPort.Envelope;
import com.ltz.content.infrastructure.client.NotificationEventClient;
import com.ltz.content.infrastructure.client.RoutingEventDelivery;
import com.ltz.content.infrastructure.messaging.outbox.OutboxDispatcher;
import com.ltz.content.infrastructure.messaging.outbox.OutboxStore;

/**
 * Haber bildirimlerinin outbox aktarımı (2026-12-19): gerçek HTTP uçlarıyla üretilen {@code NewsUpvoted} ve
 * {@code NewsCommented} olayları gerçek PostgreSQL'deki {@code outbox_events} tablosundan alınıp teslim portuna
 * notification-service zarfı olarak verilir. Teslim edilen olay SENT olur ve tekrar gönderilmez; başarısız teslim geri
 * çekilmeyle yeniden denenir, son denemede FAILED olur; tanınmayan olay alıcıya hiç gönderilmeden FAILED olur.
 *
 * <p>Teslim portu kayıt tutan bir test uygulamasıdır; gerçek {@link NotificationEventClient}'in HTTP davranışı
 * {@code NotificationEventClientTest}'te, alıcının kabulü notification-service {@code NewsNotificationTest}'te sınanır. Aynı
 * veritabanını paylaşan diğer test sınıflarının olayları da partiye girebilir; doğrulamalar yalnız bu testin içeriklerine
 * bakar.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class NewsNotificationRelayHttpIntegrationTest extends ContentApiTestSupport {

	@Autowired
	private OutboxStore store;

	@Autowired
	private EventDeliveryPort configuredDelivery;

	/** Teslim edilen zarfları kaydeder; {@code failing} açıkken her teslimi reddeder. */
	private static final class RecordingDelivery implements EventDeliveryPort {

		private final List<Envelope> delivered = new CopyOnWriteArrayList<>();
		private final boolean failing;

		RecordingDelivery(boolean failing) {
			this.failing = failing;
		}

		@Override
		public void deliver(Envelope envelope) {
			if (failing) {
				throw new IllegalStateException("notification-service unavailable");
			}
			delivered.add(envelope);
		}

		@Override
		public boolean isConfigured() {
			return true;
		}

		List<Envelope> about(String contentId) {
			return delivered.stream().filter(envelope -> contentId.equals(envelope.payload().get("contentId"))).toList();
		}
	}

	private OutboxDispatcher dispatcher(EventDeliveryPort delivery, int maxAttempts) {
		return new OutboxDispatcher(store, delivery, Clock.systemUTC(), 10_000, maxAttempts, 10, 60);
	}

	private Map<String, Object> row(UUID eventId) {
		return jdbc.queryForMap("select status, attempts, next_attempt_at, sent_at from outbox_events where id = ?", eventId);
	}

	private UUID upvoteEvent(String contentId) {
		return jdbc.queryForObject("select id from outbox_events where event_type = 'NewsUpvoted' and aggregate_id = ?",
				UUID.class, UUID.fromString(contentId));
	}

	@Test
	void theRealDeliveryTargetIsTheNotificationClientAndItStaysIdleWithoutAServiceSecret() {
		assertThat(configuredDelivery).isInstanceOf(RoutingEventDelivery.class);
		// Test ortamında Auth istemci gizli anahtarı yoktur: relay hiçbir olayı denemez, olaylar PENDING bekler.
		assertThat(configuredDelivery.isConfigured()).isFalse();
	}

	@Test
	void upvoteAndCommentReachTheReceiverAsNotificationEnvelopesExactlyOnce() throws IOException, InterruptedException {
		UUID owner = newAccount();
		UUID reader = newAccount();
		String id = published(token(owner), "NEWS");
		call("PUT", CONTENTS + "/" + id + "/vote", token(reader), "{\"vote\":\"UP\"}");
		String commentId = call("POST", CONTENTS + "/" + id + "/comments", token(reader), "{\"body\":\"Guzel haber\"}")
				.text("id");

		RecordingDelivery receiver = new RecordingDelivery(false);
		dispatcher(receiver, 10).dispatchBatch();

		List<Envelope> envelopes = receiver.about(id);
		assertThat(envelopes).extracting(Envelope::eventType).containsExactlyInAnyOrder("NewsUpvoted", "NewsCommented");
		Envelope upvote = envelopes.stream().filter(envelope -> envelope.eventType().equals("NewsUpvoted")).findFirst()
				.orElseThrow();
		assertThat(upvote.producer()).isEqualTo("content-service");
		assertThat(upvote.eventVersion()).isEqualTo(1);
		assertThat(upvote.aggregateId()).hasToString(id);
		assertThat(upvote.eventId()).isEqualTo(upvoteEvent(id));
		assertThat(upvote.payload()).containsEntry("recipientId", owner.toString())
				.containsEntry("actorId", reader.toString()).doesNotContainKeys("title", "body");

		Envelope comment = envelopes.stream().filter(envelope -> envelope.eventType().equals("NewsCommented")).findFirst()
				.orElseThrow();
		assertThat(comment.aggregateId()).hasToString(commentId);
		assertThat(comment.payload()).containsEntry("recipientIds", List.of(owner.toString()))
				.containsEntry("isReply", false).doesNotContainKey("body");

		Map<String, Object> sent = row(upvote.eventId());
		assertThat(sent.get("status")).isEqualTo("SENT");
		assertThat(sent.get("sent_at")).isNotNull();
		assertThat(sent.get("next_attempt_at")).isNull();

		// Teslim edilmiş olay ikinci turda tekrar gönderilmez.
		RecordingDelivery again = new RecordingDelivery(false);
		dispatcher(again, 10).dispatchBatch();
		assertThat(again.about(id)).isEmpty();
	}

	@Test
	void failedDeliveryIsRetriedLaterAndGivesUpAfterTheLastAttempt() throws IOException, InterruptedException {
		String id = published(token(newAccount()), "NEWS");
		call("PUT", CONTENTS + "/" + id + "/vote", token(newAccount()), "{\"vote\":\"UP\"}");
		UUID event = upvoteEvent(id);
		OutboxDispatcher dispatcher = dispatcher(new RecordingDelivery(true), 2);

		Instant before = Instant.now();
		dispatcher.dispatchBatch();
		Map<String, Object> retrying = row(event);
		assertThat(retrying.get("status")).isEqualTo("PENDING");
		assertThat(retrying.get("attempts")).isEqualTo(1);
		// Taban geri çekilme 10 sn: olay hemen yeniden alınmaz.
		assertThat(((java.sql.Timestamp) retrying.get("next_attempt_at")).toInstant()).isAfter(before.plusSeconds(5));
		dispatcher.dispatchBatch();
		assertThat(row(event).get("attempts")).isEqualTo(1);

		jdbc.update("update outbox_events set next_attempt_at = now() - interval '1 second' where id = ?", event);
		dispatcher.dispatchBatch();
		Map<String, Object> failed = row(event);
		assertThat(failed.get("status")).isEqualTo("FAILED");
		assertThat(failed.get("attempts")).isEqualTo(2);
		assertThat(failed.get("next_attempt_at")).isNull();
		assertThat(failed.get("sent_at")).isNull();
	}

	@Test
	void unknownEventTypeFailsAtOnceWithoutReachingTheReceiver() {
		UUID event = UUID.randomUUID();
		UUID aggregate = UUID.randomUUID();
		jdbc.update("""
				insert into outbox_events (id, aggregate_type, aggregate_id, event_type, event_version, payload, occurred_at,
				                           status, attempts, next_attempt_at)
				values (?, 'CONTENT', ?, 'NewsShared', 1, cast(? as jsonb), now(), 'PENDING', 0, now() - interval '1 minute')
				""", event, aggregate, "{\"contentId\":\"" + aggregate + "\"}");
		// Vakti çoktan gelmiş olay: next_attempt_at veritabanı saatiyle yazılır, gönderici uygulama saatiyle seçer; Docker/WSL
		// saati birkaç ms ileride olabildiğinden "now()" tek başına olayın seçileceğini garanti etmez.

		RecordingDelivery receiver = new RecordingDelivery(false);
		dispatcher(receiver, 10).dispatchBatch();

		assertThat(receiver.about(aggregate.toString())).isEmpty();
		Map<String, Object> failed = row(event);
		assertThat(failed.get("status")).isEqualTo("FAILED");
		assertThat(failed.get("attempts")).isEqualTo(1);
	}
}
