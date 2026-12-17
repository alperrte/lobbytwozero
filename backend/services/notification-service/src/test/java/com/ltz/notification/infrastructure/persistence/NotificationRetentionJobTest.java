package com.ltz.notification.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.ltz.notification.AuthTestSupport;

/** Saklama işi yalnız süresi dolmuş inbox kayıtlarını ve bildirimleri siler. */
@SpringBootTest(properties = { "logging.level.root=WARN", "ltz.notification.retention.enabled=true",
		"ltz.notification.retention.interval=PT24H" })
class NotificationRetentionJobTest extends PostgreSqlIntegrationTest {

	@Autowired
	private JdbcTemplate jdbc;
	@Autowired
	private NotificationRetentionJob job;

	@DynamicPropertySource
	static void authProperties(DynamicPropertyRegistry registry) {
		registry.add("ltz.notification.auth.jwks-uri", AuthTestSupport::jwksUri);
	}

	@BeforeEach
	void clean() {
		assertNotEquals("notification_db", jdbc.queryForObject("select current_database()", String.class));
		jdbc.execute("truncate table notifications, notification_preferences, inbox_events");
	}

	@Test
	void purgesOnlyExpiredRows() {
		Instant now = Instant.now();
		insertInbox(now.minus(31, ChronoUnit.DAYS));
		insertInbox(now.minus(1, ChronoUnit.DAYS));
		insertNotification(now.minus(91, ChronoUnit.DAYS));
		insertNotification(now.minus(10, ChronoUnit.DAYS));

		job.purge();

		assertEquals(1, jdbc.queryForObject("select count(*) from inbox_events", Integer.class));
		assertEquals(1, jdbc.queryForObject("select count(*) from notifications", Integer.class));
	}

	private void insertInbox(Instant processedAt) {
		jdbc.update("insert into inbox_events (event_id, event_type, producer, processed_at) values (?, ?, ?, ?)",
				UUID.randomUUID(), "EventCancelled", "event-service", Timestamp.from(processedAt));
	}

	private void insertNotification(Instant createdAt) {
		jdbc.update("""
				insert into notifications (id, user_id, type, title_key, params, source_event_id, created_at)
				values (?, ?, 'EVENT_CANCELLED', 'notification.event.cancelled', '{}'::jsonb, ?, ?)
				""", UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), Timestamp.from(createdAt));
	}
}
