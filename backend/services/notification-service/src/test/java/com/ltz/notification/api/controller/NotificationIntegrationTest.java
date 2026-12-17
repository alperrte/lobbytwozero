package com.ltz.notification.api.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.ltz.notification.AuthTestSupport;
import com.ltz.notification.infrastructure.persistence.PostgreSqlIntegrationTest;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Uçtan uca alım ve kullanıcı akışı: gerçek PostgreSQL/Flyway (V151), gerçek güvenlik zinciri (RS256 imza, JWKS, typ,
 * aud, sub, scope) ve gerçek SQL. Token'lar test anahtarıyla imzalanır; doğrulama atlanmaz.
 */
@SpringBootTest(properties = { "logging.level.root=WARN", "ltz.notification.retention.enabled=false",
		"ltz.notification.ingest.max-recipients=3" })
class NotificationIntegrationTest extends PostgreSqlIntegrationTest {

	private static final String EVENTS = "/internal/events";
	private static final String API = "/api/v1/notification";
	private static final String PRODUCER = "event-service";
	private static final UUID ALICE = UUID.fromString("0198a3c2-0000-7000-8000-00000000a11c");
	private static final UUID BOB = UUID.fromString("0198a3c2-0000-7000-8000-000000000b0b");
	private static final UUID ORGANIZER = UUID.fromString("0198a3c2-0000-7000-8000-0000000000aa");

	private final JsonMapper json = JsonMapper.builder().build();

	@Autowired
	private WebApplicationContext context;
	@Autowired
	private JdbcTemplate jdbc;
	private MockMvc mvc;

	@DynamicPropertySource
	static void authProperties(DynamicPropertyRegistry registry) {
		registry.add("ltz.notification.auth.jwks-uri", AuthTestSupport::jwksUri);
	}

	@BeforeEach
	void clean() {
		String database = jdbc.queryForObject("select current_database()", String.class);
		assertNotEquals("notification_db", database, "Veri temizliği yalnız geçici test veritabanında çalışır.");
		jdbc.execute("truncate table notifications, notification_preferences, inbox_events");
		mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
	}

	// ---- Alım: kimlik ve yetki ----

	@Test
	void ingestRequiresServiceTokenWithIngestScope() throws Exception {
		String body = envelope(UUID.randomUUID(), "EventCancelled", cancelled(UUID.randomUUID(), List.of(ALICE)));
		mvc.perform(post(EVENTS).contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isUnauthorized());
		mvc.perform(post(EVENTS).header("Authorization", bearer(AuthTestSupport.userToken(ALICE)))
				.contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isUnauthorized());
		mvc.perform(post(EVENTS).header("Authorization", bearer(AuthTestSupport.serviceToken(PRODUCER, "account:erase")))
				.contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
		String foreignAudience = AuthTestSupport.serviceToken(PRODUCER, "events:ingest",
				claims -> claims.audience("event-service"));
		mvc.perform(post(EVENTS).header("Authorization", bearer(foreignAudience))
				.contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isUnauthorized());
		assertEquals(0, count("notifications"));
	}

	@Test
	void producerMustMatchTokenCallerAndOwnTheEventType() throws Exception {
		String body = envelope(UUID.randomUUID(), "EventCancelled", cancelled(UUID.randomUUID(), List.of(ALICE)));
		mvc.perform(post(EVENTS).header("Authorization", bearer(AuthTestSupport.serviceToken("community-service",
				"events:ingest"))).contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isForbidden());

		UUID eventId = UUID.randomUUID();
		Map<String, Object> envelope = envelopeMap(UUID.randomUUID(), "EventCancelled", cancelled(eventId, List.of(ALICE)),
				eventId);
		envelope.put("producer", "community-service");
		mvc.perform(post(EVENTS).header("Authorization", bearer(AuthTestSupport.serviceToken("community-service",
				"events:ingest"))).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(envelope)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_EVENT"));
		assertEquals(0, count("notifications"));
		assertEquals(0, count("inbox_events"));
	}

	@Test
	void unsupportedTypeOrVersionIsNotAcknowledgedAndCanBeProcessedLater() throws Exception {
		ingest(envelope(UUID.randomUUID(), "CommentCreated", Map.of("anything", 1)))
				.andExpect(status().is(422))
				.andExpect(jsonPath("$.code").value("UNSUPPORTED_EVENT"));
		UUID eventId = UUID.randomUUID();
		UUID envelopeId = UUID.randomUUID();
		Map<String, Object> envelope = envelopeMap(envelopeId, "EventCancelled", cancelled(eventId, List.of(ALICE)),
				eventId);
		envelope.put("eventVersion", 2);
		ingest(json.writeValueAsString(envelope)).andExpect(status().is(422))
				.andExpect(jsonPath("$.code").value("UNSUPPORTED_EVENT"));
		assertEquals(0, count("notifications"));
		assertEquals(0, count("inbox_events"));

		// Reddedilen olay "işlendi" sayılmadığı için aynı kimlikle desteklenen sürüm sonradan işlenir.
		envelope.put("eventVersion", 1);
		ingest(json.writeValueAsString(envelope)).andExpect(status().isOk())
				.andExpect(jsonPath("$.outcome").value("PROCESSED"));
		assertEquals(1, count("notifications"));
	}

	@Test
	void invalidPayloadIsRejectedAndNotMarkedProcessed() throws Exception {
		UUID eventId = UUID.randomUUID();
		UUID envelopeId = UUID.randomUUID();
		Map<String, Object> payload = cancelled(eventId, List.of(ALICE));
		payload.put("title", " ");
		ingest(envelope(envelopeId, "EventCancelled", payload, eventId)).andExpect(status().isBadRequest());
		ingest(envelope(envelopeId, "EventCancelled", cancelled(UUID.randomUUID(), List.of(ALICE)), eventId))
				.andExpect(status().isBadRequest());
		ingest(envelope(envelopeId, "EventCancelled", cancelled(eventId, List.of(ALICE, BOB, ORGANIZER,
				UUID.randomUUID())), eventId)).andExpect(status().isBadRequest());
		assertEquals(0, count("inbox_events"));

		ingest(envelope(envelopeId, "EventCancelled", cancelled(eventId, List.of(ALICE)), eventId))
				.andExpect(jsonPath("$.outcome").value("PROCESSED"));
		assertEquals(1, count("notifications"));
	}

	// ---- Alım: üç bildirim türü ----

	@Test
	void cancellationCreatesOneNotificationPerRecipientAndRedeliveryIsDuplicate() throws Exception {
		UUID eventId = UUID.randomUUID();
		UUID envelopeId = UUID.randomUUID();
		Map<String, Object> payload = cancelled(eventId, List.of(ALICE, BOB, ORGANIZER));
		payload.put("actorId", ORGANIZER.toString());
		String body = envelope(envelopeId, "EventCancelled", payload, eventId);
		ingest(body).andExpect(jsonPath("$.outcome").value("PROCESSED"));
		ingest(body).andExpect(jsonPath("$.outcome").value("DUPLICATE"));

		assertEquals(2, count("notifications"));
		JsonNode page = list(ALICE, "");
		assertEquals(1, page.get("items").size());
		JsonNode item = page.get("items").get(0);
		assertEquals("EVENT_CANCELLED", item.get("type").asString());
		assertEquals("Turnuva Gecesi", item.get("params").get("eventTitle").asString());
		assertEquals("EVENT", item.get("target").get("type").asString());
		assertEquals(eventId.toString(), item.get("target").get("id").asString());
		assertFalse(item.get("read").asBoolean());
		assertEquals(0, list(ORGANIZER, "").get("items").size());
	}

	@Test
	void reminderCarriesRemainingTimeAndStaleReminderCreatesNothing() throws Exception {
		UUID eventId = UUID.randomUUID();
		Instant startsAt = Instant.now().plus(80, ChronoUnit.MINUTES);
		ingest(envelope(UUID.randomUUID(), "EventReminderDue", reminder(eventId, startsAt, List.of(ALICE)), eventId))
				.andExpect(jsonPath("$.outcome").value("PROCESSED"));
		JsonNode params = list(ALICE, "").get("items").get(0).get("params");
		long minutes = params.get("minutesUntilStart").asLong();
		assertEquals(true, minutes >= 79 && minutes <= 80, "Kalan süre teslim anına göre hesaplanır: " + minutes);
		assertEquals(startsAt.toString(), params.get("startsAt").asString());

		UUID startedEvent = UUID.randomUUID();
		ingest(envelope(UUID.randomUUID(), "EventReminderDue",
				reminder(startedEvent, Instant.now().minusSeconds(5), List.of(BOB)), startedEvent))
				.andExpect(jsonPath("$.outcome").value("PROCESSED"));
		assertEquals(0, list(BOB, "").get("items").size());
	}

	@Test
	void updateNotificationCarriesNewScheduleOnlyWhenScheduleChanged() throws Exception {
		UUID eventId = UUID.randomUUID();
		Instant startsAt = Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
		ingest(envelope(UUID.randomUUID(), "EventUpdated",
				updated(eventId, List.of("title", "startsAt"), startsAt, List.of(ALICE)), eventId))
				.andExpect(jsonPath("$.outcome").value("PROCESSED"));
		ingest(envelope(UUID.randomUUID(), "EventUpdated",
				updated(eventId, List.of("description"), startsAt, List.of(ALICE)), eventId))
				.andExpect(jsonPath("$.outcome").value("PROCESSED"));

		JsonNode items = list(ALICE, "").get("items");
		assertEquals(2, items.size());
		JsonNode descriptionOnly = items.get(0).get("params");
		JsonNode rescheduled = items.get(1).get("params");
		assertFalse(descriptionOnly.get("scheduleChanged").asBoolean());
		assertNull(descriptionOnly.get("startsAt"));
		assertEquals(true, rescheduled.get("scheduleChanged").asBoolean());
		assertEquals(startsAt.toString(), rescheduled.get("startsAt").asString());
	}

	@Test
	void disabledPreferenceSuppressesOnlyThatType() throws Exception {
		mvc.perform(put(API + "/preferences/EVENT_CANCELLED").header("Authorization", bearer(AuthTestSupport.userToken(ALICE)))
				.contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.enabled").value(false));
		UUID eventId = UUID.randomUUID();
		ingest(envelope(UUID.randomUUID(), "EventCancelled", cancelled(eventId, List.of(ALICE, BOB)), eventId))
				.andExpect(jsonPath("$.outcome").value("PROCESSED"));
		assertEquals(0, list(ALICE, "").get("items").size());
		assertEquals(1, list(BOB, "").get("items").size());

		ingest(envelope(UUID.randomUUID(), "EventUpdated",
				updated(eventId, List.of("title"), Instant.now().plusSeconds(7200), List.of(ALICE)), eventId))
				.andExpect(jsonPath("$.outcome").value("PROCESSED"));
		assertEquals(1, list(ALICE, "").get("items").size());

		JsonNode preferences = read(mvc.perform(get(API + "/preferences")
				.header("Authorization", bearer(AuthTestSupport.userToken(ALICE)))).andExpect(status().isOk()));
		assertEquals(3, preferences.size());
		mvc.perform(put(API + "/preferences/UNKNOWN").header("Authorization", bearer(AuthTestSupport.userToken(ALICE)))
				.contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("UNKNOWN_NOTIFICATION_TYPE"));
	}

	// ---- Kullanıcı uçları ----

	@Test
	void userSeesAndMarksOnlyOwnNotifications() throws Exception {
		UUID eventId = UUID.randomUUID();
		ingest(envelope(UUID.randomUUID(), "EventCancelled", cancelled(eventId, List.of(ALICE, BOB)), eventId));
		String bobsNotification = list(BOB, "").get("items").get(0).get("id").asString();

		mvc.perform(post(API + "/notifications/" + bobsNotification + "/read")
				.header("Authorization", bearer(AuthTestSupport.userToken(ALICE))))
				.andExpect(status().isNotFound());
		assertEquals(1, unread(BOB));

		mvc.perform(post(API + "/notifications/" + bobsNotification + "/read")
				.header("Authorization", bearer(AuthTestSupport.userToken(BOB))))
				.andExpect(status().isNoContent());
		mvc.perform(post(API + "/notifications/" + bobsNotification + "/read")
				.header("Authorization", bearer(AuthTestSupport.userToken(BOB))))
				.andExpect(status().isNoContent());
		assertEquals(0, unread(BOB));
		assertEquals(1, unread(ALICE));
		assertEquals(true, list(BOB, "").get("items").get(0).get("read").asBoolean());

		mvc.perform(post(API + "/notifications/read-all").header("Authorization", bearer(AuthTestSupport.userToken(ALICE))))
				.andExpect(status().isNoContent());
		assertEquals(0, unread(ALICE));
	}

	@Test
	void userEndpointsRejectMissingOrServiceTokens() throws Exception {
		mvc.perform(get(API + "/notifications")).andExpect(status().isUnauthorized());
		mvc.perform(get(API + "/notifications/unread-count")
				.header("Authorization", bearer(AuthTestSupport.serviceToken(PRODUCER, "events:ingest"))))
				.andExpect(status().isUnauthorized());
		mvc.perform(get("/internal/anything")
				.header("Authorization", bearer(AuthTestSupport.serviceToken(PRODUCER, "events:ingest"))))
				.andExpect(status().isForbidden());
	}

	@Test
	void listIsPagedWithOpaqueCursorAndValidatesInput() throws Exception {
		for (int index = 0; index < 5; index++) {
			UUID eventId = UUID.randomUUID();
			ingest(envelope(UUID.randomUUID(), "EventCancelled", cancelled(eventId, List.of(ALICE)), eventId));
		}
		JsonNode first = list(ALICE, "?limit=2");
		assertEquals(2, first.get("items").size());
		String cursor = first.get("nextCursor").asString();
		assertNotNull(cursor);
		JsonNode second = list(ALICE, "?limit=2&cursor=" + cursor);
		JsonNode third = list(ALICE, "?limit=2&cursor=" + second.get("nextCursor").asString());
		assertEquals(1, third.get("items").size());
		assertEquals(true, third.get("nextCursor").isNull());
		List<String> ids = new ArrayList<>();
		for (JsonNode page : List.of(first, second, third)) {
			page.get("items").forEach(item -> ids.add(item.get("id").asString()));
		}
		assertEquals(5, ids.stream().distinct().count());

		mvc.perform(get(API + "/notifications?limit=51").header("Authorization", bearer(AuthTestSupport.userToken(ALICE))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
		mvc.perform(get(API + "/notifications?cursor=bm90LWEtY3Vyc29y")
				.header("Authorization", bearer(AuthTestSupport.userToken(ALICE))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_CURSOR"));
	}

	// ---- Hesap silme ----

	@Test
	void accountErasureDeletesOnlyThatUsersDataAndRequiresAuthBoundToken() throws Exception {
		UUID eventId = UUID.randomUUID();
		ingest(envelope(UUID.randomUUID(), "EventCancelled", cancelled(eventId, List.of(ALICE, BOB)), eventId));
		mvc.perform(put(API + "/preferences/EVENT_UPDATED").header("Authorization", bearer(AuthTestSupport.userToken(ALICE)))
				.contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}")).andExpect(status().isOk());

		String path = "/internal/v1/accounts/" + ALICE;
		mvc.perform(delete(path).header("Authorization", bearer(AuthTestSupport.serviceToken("event-service",
				"account:erase", claims -> claims.claim("account_id", ALICE.toString())))))
				.andExpect(status().isForbidden());
		mvc.perform(delete(path).header("Authorization", bearer(AuthTestSupport.serviceToken("auth-service",
				"account:erase", claims -> claims.claim("account_id", BOB.toString())))))
				.andExpect(status().isForbidden());
		assertEquals(2, count("notifications"));

		mvc.perform(delete(path).header("Authorization", bearer(AuthTestSupport.serviceToken("auth-service",
				"account:erase", claims -> claims.claim("account_id", ALICE.toString())))))
				.andExpect(status().isNoContent());
		assertEquals(1, count("notifications"));
		assertEquals(0, count("notification_preferences"));
		assertEquals(1, list(BOB, "").get("items").size());
	}

	// ---- Yardımcılar ----

	private ResultActions ingest(String body) throws Exception {
		return mvc.perform(post(EVENTS)
				.header("Authorization", bearer(AuthTestSupport.serviceToken(PRODUCER, "events:ingest")))
				.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private JsonNode list(UUID user, String query) throws Exception {
		return read(mvc.perform(get(API + "/notifications" + query)
				.header("Authorization", bearer(AuthTestSupport.userToken(user)))).andExpect(status().isOk()));
	}

	private int unread(UUID user) throws Exception {
		return read(mvc.perform(get(API + "/notifications/unread-count")
				.header("Authorization", bearer(AuthTestSupport.userToken(user)))).andExpect(status().isOk()))
				.get("unreadCount").asInt();
	}

	private JsonNode read(ResultActions result) throws Exception {
		return json.readTree(result.andReturn().getResponse().getContentAsString());
	}

	private int count(String table) {
		return jdbc.queryForObject("select count(*) from " + table, Integer.class);
	}

	private String envelope(UUID envelopeId, String type, Map<String, Object> payload) {
		return json.writeValueAsString(envelopeMap(envelopeId, type, payload, UUID.randomUUID()));
	}

	private String envelope(UUID envelopeId, String type, Map<String, Object> payload, UUID aggregateId) {
		return json.writeValueAsString(envelopeMap(envelopeId, type, payload, aggregateId));
	}

	private static Map<String, Object> envelopeMap(UUID envelopeId, String type, Map<String, Object> payload,
			UUID aggregateId) {
		Map<String, Object> envelope = new LinkedHashMap<>();
		envelope.put("eventId", envelopeId.toString());
		envelope.put("eventType", type);
		envelope.put("eventVersion", 1);
		envelope.put("occurredAt", Instant.now().toString());
		envelope.put("producer", PRODUCER);
		envelope.put("aggregateId", aggregateId.toString());
		envelope.put("payload", payload);
		return envelope;
	}

	private static Map<String, Object> cancelled(UUID eventId, List<UUID> recipients) {
		Map<String, Object> payload = new LinkedHashMap<>();
		payload.put("eventId", eventId.toString());
		payload.put("title", "Turnuva Gecesi");
		payload.put("recipientIds", recipients.stream().map(UUID::toString).toList());
		return payload;
	}

	private static Map<String, Object> reminder(UUID eventId, Instant startsAt, List<UUID> recipients) {
		Map<String, Object> payload = cancelled(eventId, recipients);
		payload.put("startsAt", startsAt.toString());
		return payload;
	}

	private static Map<String, Object> updated(UUID eventId, List<String> fields, Instant startsAt,
			List<UUID> recipients) {
		Map<String, Object> payload = reminder(eventId, startsAt, recipients);
		payload.put("endsAt", startsAt.plus(2, ChronoUnit.HOURS).toString());
		payload.put("changedFields", fields);
		return payload;
	}

	private static String bearer(String token) {
		return "Bearer " + token;
	}
}
