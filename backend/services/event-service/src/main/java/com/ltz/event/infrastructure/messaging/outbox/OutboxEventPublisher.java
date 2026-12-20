package com.ltz.event.infrastructure.messaging.outbox;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.event.application.port.DomainEventPublisher;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * {@link DomainEventPublisher}'ın outbox uygulaması. {@code MANDATORY}: olay yalnız iş verisiyle aynı transaction'da
 * yazılabilir; transaction yoksa çağrı hata verir (olay "yarım" kalamaz). Olay kimliği (UUID) alıcıdaki
 * tekilleştirmenin anahtarıdır.
 */
@Component
public class OutboxEventPublisher implements DomainEventPublisher {

	private final JdbcClient jdbc;
	private final JsonMapper jsonMapper = JsonMapper.builder().build();

	public OutboxEventPublisher(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** İşlem tamamlanmadan olay zarfını outbox tablosuna yazar. */
	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void publish(String aggregateType, UUID aggregateId, String eventType, Map<String, Object> payload,
			Instant occurredAt) {
		jdbc.sql("""
				insert into outbox_events (id, aggregate_type, aggregate_id, event_type, event_version, payload,
				                           occurred_at, status, attempts, next_attempt_at)
				values (:id, :aggregateType, :aggregateId, :eventType, 1, cast(:payload as jsonb), :occurredAt,
				        'PENDING', 0, :occurredAt)
				""")
				.param("id", UUID.randomUUID())
				.param("aggregateType", aggregateType)
				.param("aggregateId", aggregateId)
				.param("eventType", eventType)
				.param("payload", toJson(payload))
				.param("occurredAt", occurredAt.atOffset(ZoneOffset.UTC))
				.update();
	}

	/** Bildirim yükünü saklama için JSON metnine dönüştürür. */
	private String toJson(Map<String, Object> payload) {
		try {
			return jsonMapper.writeValueAsString(payload);
		} catch (JacksonException exception) {
			throw new IllegalStateException("Outbox payload could not be serialized", exception);
		}
	}
}
