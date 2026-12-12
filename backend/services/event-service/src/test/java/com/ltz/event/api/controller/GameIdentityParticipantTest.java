package com.ltz.event.api.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.ltz.event.AuthTestSupport;
import com.ltz.event.application.port.GameCatalogPort;
import com.ltz.event.application.port.GameIdentityDecisionPort;
import com.ltz.event.application.port.GameIdentityDecisionPort.GameDecision;
import com.ltz.event.application.service.EventWriter;
import com.ltz.event.application.service.GameIdentityDecisionResolver;
import com.ltz.event.domain.entity.Event;
import com.ltz.event.domain.enums.EventType;
import com.ltz.event.domain.exception.GameIdentityException;
import com.ltz.event.infrastructure.persistence.PostgreSqlIntegrationTest;
import com.nimbusds.jwt.JWTClaimsSet;

/**
 * GAME-26 katılımcı sözleşmesi (Event): gerçek PostgreSQL/Flyway, gerçek güvenlik zinciri (imza/JWKS/audience/subject/scope) ve gerçek
 * yazma engeli. Game'e giden karar sorgusu {@link GameIdentityDecisionPort} sahte nesnesidir (gerçek HTTP istemcisi ayrı testtedir).
 */
@SpringBootTest(properties = { "logging.level.root=WARN", "ltz.event.game-identity.resolver.enabled=false",
		"ltz.event.game-identity.resolver.grace=PT0S" })
class GameIdentityParticipantTest extends PostgreSqlIntegrationTest {

	private static final String BASE = "/internal/v1/game-identity/operations/";
	private static final UUID SOURCE = UUID.fromString("10000000-0000-4000-8000-000000000001");
	private static final UUID TARGET = UUID.fromString("10000000-0000-4000-8000-000000000002");
	private static final UUID ORGANIZER = UUID.fromString("0198a3c2-7b1e-7d44-9a55-3f1c2b4d5e66");

	@Autowired
	private WebApplicationContext context;
	@Autowired
	private JdbcTemplate jdbc;
	@Autowired
	private EventWriter writer;
	@Autowired
	private GameIdentityDecisionResolver resolver;
	@MockitoBean
	private GameIdentityDecisionPort game;
	@MockitoBean
	private GameCatalogPort catalog;
	private MockMvc mvc;

	@DynamicPropertySource
	static void authProperties(DynamicPropertyRegistry registry) {
		registry.add("ltz.event.auth.jwks-uri", AuthTestSupport::jwksUri);
	}

	@BeforeEach
	void clean() {
		String database = jdbc.queryForObject("SELECT current_database()", String.class);
		assertFalse(database.equals("event_db") || database.equals("event-service"),
				"Veri temizliği yalnız geçici test veritabanında çalışır.");
		jdbc.update("DELETE FROM game_identity_operations");
		jdbc.update("DELETE FROM event_participations");
		jdbc.update("DELETE FROM events");
		reset(game, catalog);
		when(game.decision(any())).thenReturn(Optional.empty());
		when(catalog.isAvailable(any())).thenReturn(true);
		mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
	}

	// ---- HTTP sözleşmesi ----

	@Test
	void prepareWithoutReferencesBlocksAndIsIdempotent() throws Exception {
		UUID operation = UUID.randomUUID();
		for (int attempt = 0; attempt < 2; attempt++) {
			prepare(operation, "REASSIGN", SOURCE, TARGET).andExpect(status().isOk())
					.andExpect(jsonPath("$.participant").value("event-service"))
					.andExpect(jsonPath("$.state").value("PREPARED"))
					.andExpect(jsonPath("$.references.length()").value(2))
					.andExpect(jsonPath("$.references[0].count").value(0))
					.andExpect(jsonPath("$.references[1].count").value(0));
		}
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM game_identity_operations", Integer.class));
		read(operation).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("PREPARED"));
		assertTrue(blocked(SOURCE) && blocked(TARGET));
	}

	@Test
	void existingEventReferenceOnEitherGameIsRejectedAndRecorded() throws Exception {
		writer.save(event(TARGET));
		UUID operation = UUID.randomUUID();
		prepare(operation, "REASSIGN", SOURCE, TARGET).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("GAME_REFERENCES_EXIST"));
		read(operation).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("REJECTED"))
				.andExpect(jsonPath("$.references[1].count").value(1));
		assertFalse(blocked(SOURCE) || blocked(TARGET), "Reddeden katılımcıda gereksiz engel kalmamalı.");
		writer.save(event(SOURCE)); // engel yok
		finish(operation, "ABORTED", SOURCE, TARGET, 1).andExpect(status().isOk())
				.andExpect(jsonPath("$.state").value("ABORTED"));
		assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM events", Integer.class), "Kullanıcı verisi korunur.");
	}

	@Test
	void cancelledAndPastEventsStillCountAsReferences() throws Exception {
		writer.save(event(SOURCE));
		jdbc.update("UPDATE events SET status = 'CANCELLED' WHERE game_id = ?", SOURCE);
		prepare(UUID.randomUUID(), "SPLIT", SOURCE, TARGET).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("GAME_REFERENCES_EXIST"));
		assertEquals(SOURCE, jdbc.queryForObject("SELECT game_id FROM events", UUID.class), "Etkinlik başka oyuna taşınmaz.");
	}

	@Test
	void eventsWithoutAGameDoNotCountAsReferences() throws Exception {
		writer.save(Event.schedule(ORGANIZER, EventType.TOURNAMENT, "Oyunsuz", "Açıklama", future(), future().plusSeconds(3600), Instant.now()));
		prepare(UUID.randomUUID(), "REASSIGN", SOURCE, TARGET).andExpect(status().isOk());
	}

	@Test
	void differentBodyForSameOperationIsConflictAndOriginalSurvives() throws Exception {
		UUID operation = UUID.randomUUID();
		prepare(operation, "REASSIGN", SOURCE, TARGET).andExpect(status().isOk());
		prepare(operation, "SPLIT", SOURCE, TARGET).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("GAME_IDENTITY_OPERATION_CONFLICT"));
		prepare(operation, "REASSIGN", SOURCE, UUID.randomUUID()).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("GAME_IDENTITY_OPERATION_CONFLICT"));
		read(operation).andExpect(jsonPath("$.state").value("PREPARED")).andExpect(jsonPath("$.kind").value("REASSIGN"));
	}

	@Test
	void abortBeforePrepareLeavesTombstoneSoLatePrepareCannotBlock() throws Exception {
		UUID operation = UUID.randomUUID();
		finish(operation, "ABORTED", SOURCE, TARGET, 1).andExpect(status().isOk())
				.andExpect(jsonPath("$.state").value("ABORTED"));
		prepare(operation, "REASSIGN", SOURCE, TARGET).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("GAME_IDENTITY_DECISION_CONFLICT"));
		assertFalse(blocked(SOURCE));
		finish(operation, "ABORTED", SOURCE, TARGET, 1).andExpect(status().isOk());
		finish(operation, "COMMITTED", SOURCE, TARGET, 1).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("GAME_IDENTITY_DECISION_CONFLICT"));
	}

	@Test
	void commitIsOnlyAcceptedForPreparedParticipantAndIsFinal() throws Exception {
		UUID unknown = UUID.randomUUID();
		finish(unknown, "COMMITTED", SOURCE, TARGET, 1).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("GAME_IDENTITY_DECISION_CONFLICT"));
		assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM game_identity_operations WHERE operation_id = ?",
				Integer.class, unknown));

		UUID operation = UUID.randomUUID();
		prepare(operation, "REASSIGN", SOURCE, TARGET).andExpect(status().isOk());
		finish(operation, "COMMITTED", SOURCE, TARGET, 3).andExpect(status().isOk())
				.andExpect(jsonPath("$.state").value("COMMITTED"));
		finish(operation, "COMMITTED", SOURCE, TARGET, 3).andExpect(status().isOk());
		finish(operation, "ABORTED", SOURCE, TARGET, 3).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("GAME_IDENTITY_DECISION_CONFLICT"));
		assertFalse(blocked(SOURCE), "Kesin karardan sonra engel kalkar.");
		read(operation).andExpect(jsonPath("$.state").value("COMMITTED")).andExpect(jsonPath("$.decisionVersion").value(3));
	}

	@Test
	void finalizeWithMismatchedBodyIsConflict() throws Exception {
		UUID operation = UUID.randomUUID();
		prepare(operation, "REASSIGN", SOURCE, TARGET).andExpect(status().isOk());
		finish(operation, "ABORTED", SOURCE, UUID.randomUUID(), 1).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("GAME_IDENTITY_OPERATION_CONFLICT"));
		assertTrue(blocked(SOURCE), "Uyumsuz karar engeli kaldırmamalı.");
	}

	@Test
	void overlappingSecondOperationIsRejectedWhileFirstIsOpen() throws Exception {
		UUID first = UUID.randomUUID();
		UUID second = UUID.randomUUID();
		prepare(first, "REASSIGN", SOURCE, TARGET).andExpect(status().isOk());
		prepare(second, "SPLIT", TARGET, UUID.randomUUID()).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("GAME_IDENTITY_OPERATION_IN_PROGRESS"));
		read(second).andExpect(jsonPath("$.state").value("REJECTED"));
		assertTrue(blocked(TARGET));
		finish(first, "ABORTED", SOURCE, TARGET, 1).andExpect(status().isOk());
		assertFalse(blocked(TARGET));
	}

	@Test
	void unknownOperationStatusIsNotFound() throws Exception {
		read(UUID.randomUUID()).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("GAME_IDENTITY_OPERATION_NOT_FOUND"));
	}

	@Test
	void invalidBodiesAreBadRequest() throws Exception {
		UUID operation = UUID.randomUUID();
		for (String json : List.of(body(2, "REASSIGN", SOURCE, TARGET), body(1, "MERGE", SOURCE, TARGET),
				body(1, null, SOURCE, TARGET), body(1, "REASSIGN", SOURCE, SOURCE), body(1, "REASSIGN", null, TARGET),
				"{\"contractVersion\":1,\"kind\":\"REASSIGN\",\"sourceGameId\":\"x\",\"targetGameId\":\"y\"}",
				"{\"contractVersion\":1,\"kind\":\"REASSIGN\",\"sourceGameId\":\"" + SOURCE + "\",\"targetGameId\":\""
						+ TARGET + "\",\"extra\":1}")) {
			call(post(BASE + operation + "/prepare"), "game-identity:prepare", json).andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("INVALID_GAME_IDENTITY_OPERATION"));
		}
		call(post(BASE + "not-a-uuid/prepare"), "game-identity:prepare", body(1, "REASSIGN", SOURCE, TARGET))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_GAME_IDENTITY_OPERATION"));
		call(post(BASE + operation + "/finalize"), "game-identity:finalize",
				finalizeBody("REASSIGN", SOURCE, TARGET, "MAYBE", 1)).andExpect(status().isBadRequest());
		call(post(BASE + operation + "/finalize"), "game-identity:finalize",
				finalizeBody("REASSIGN", SOURCE, TARGET, "ABORTED", 0)).andExpect(status().isBadRequest());
		assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM game_identity_operations", Integer.class));
	}

	// ---- Kimlik doğrulama / yetki ----

	@Test
	void onlyGameServiceTokenWithTheExactScopeIsAccepted() throws Exception {
		UUID operation = UUID.randomUUID();
		String json = body(1, "REASSIGN", SOURCE, TARGET);
		mvc.perform(post(BASE + operation + "/prepare").contentType(MediaType.APPLICATION_JSON).content(json))
				.andExpect(status().isUnauthorized());
		// Başka servis, doğru kapsamla bile yetkisizdir.
		send(post(BASE + operation + "/prepare"), claims("game-identity:prepare").subject("svc:lfp-service"), json)
				.andExpect(status().isForbidden());
		// Yanlış / başka uç kapsamı, kapsamsız, ADMIN rolü, scp yedeği.
		for (var claims : List.of(claims("game-identity:finalize"), claims("game-identity:read"),
				claims("game-references:read"), claims("account:erase"), claims("game-identity:decision:read"),
				claims(null).claim("roles", List.of("ADMIN")).claim("scp", List.of("game-identity:prepare")))) {
			send(post(BASE + operation + "/prepare"), claims, json).andExpect(status().isForbidden());
		}
		// Başka hedef servis audience'ı, çoklu audience ve kullanıcı token'ı.
		send(post(BASE + operation + "/prepare"), claims("game-identity:prepare").audience("review-service"), json)
				.andExpect(status().isUnauthorized());
		send(post(BASE + operation + "/prepare"),
				claims("game-identity:prepare").audience(List.of("event-service", "review-service")), json)
				.andExpect(status().isUnauthorized());
		mvc.perform(post(BASE + operation + "/prepare").contentType(MediaType.APPLICATION_JSON).content(json)
				.header("Authorization", "Bearer " + AuthTestSupport.userToken(UUID.randomUUID(), "ADMIN")))
				.andExpect(status().isUnauthorized());
		// Yanlış issuer ve süresi dolmuş token reddedilir.
		send(post(BASE + operation + "/prepare"), claims("game-identity:prepare").issuer("evil-issuer"), json)
				.andExpect(status().isUnauthorized());
		Instant past = Instant.now().minusSeconds(3600);
		send(post(BASE + operation + "/prepare"), claims("game-identity:prepare").issueTime(Date.from(past.minusSeconds(30)))
				.notBeforeTime(Date.from(past.minusSeconds(30))).expirationTime(Date.from(past)), json)
				.andExpect(status().isUnauthorized());
		assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM game_identity_operations", Integer.class),
				"Reddedilen çağrı veri yazmamalı.");
		// Her uç yalnız kendi kapsamını kabul eder.
		send(post(BASE + operation + "/finalize"), claims("game-identity:prepare"),
				finalizeBody("REASSIGN", SOURCE, TARGET, "ABORTED", 1)).andExpect(status().isForbidden());
		send(get(BASE + operation), claims("game-identity:finalize"), null).andExpect(status().isForbidden());
	}

	// ---- Yazma engeli ----

	@Test
	void writesToABlockedGameAreRefusedUntilTheDecisionAndUnrelatedGamesAreFree() throws Exception {
		UUID operation = UUID.randomUUID();
		prepare(operation, "REASSIGN", SOURCE, TARGET).andExpect(status().isOk());
		for (UUID blocked : List.of(SOURCE, TARGET)) {
			var candidate = event(blocked);
			var error = assertThrows(GameIdentityException.class, () -> writer.save(candidate));
			assertEquals(409, error.status());
			assertEquals("GAME_IDENTITY_OPERATION_IN_PROGRESS", error.code());
		}
		assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM events", Integer.class));
		writer.save(event(UUID.randomUUID())); // ilgisiz oyun serbest
		writer.save(Event.schedule(ORGANIZER, EventType.TOURNAMENT, "Oyunsuz", "Açıklama", future(), future().plusSeconds(3600), Instant.now()));
		finish(operation, "ABORTED", SOURCE, TARGET, 1).andExpect(status().isOk());
		writer.save(event(SOURCE));
		assertEquals(3, jdbc.queryForObject("SELECT count(*) FROM events", Integer.class));
	}

	@Test
	void userEndpointReturnsTheCodedConflictWhileTheGameIsBlocked() throws Exception {
		prepare(UUID.randomUUID(), "REASSIGN", SOURCE, TARGET).andExpect(status().isOk());
		String body = "{\"type\":\"TOURNAMENT\",\"title\":\"Bahar Turnuvası\",\"description\":\"Eleme usulü.\",\"gameId\":\"" + SOURCE
				+ "\",\"startsAt\":\"" + future() + "\",\"endsAt\":\"" + future().plusSeconds(10_800) + "\"}";
		mvc.perform(post("/api/v1/event/events").contentType(MediaType.APPLICATION_JSON).content(body)
				.header("Authorization", "Bearer " + AuthTestSupport.userToken(ORGANIZER, "PLAYER")))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("GAME_IDENTITY_OPERATION_IN_PROGRESS"));
		assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM events", Integer.class));
	}

	@Test
	void updatingAnEventOntoABlockedGameIsRefusedWhileKeepingItsGameStaysPossible() throws Exception {
		UUID free = UUID.randomUUID();
		UUID eventId = writer.save(event(free)).getId();
		prepare(UUID.randomUUID(), "REASSIGN", SOURCE, TARGET).andExpect(status().isOk());

		updateGame(eventId, SOURCE).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("GAME_IDENTITY_OPERATION_IN_PROGRESS"));
		assertEquals(free, jdbc.queryForObject("SELECT game_id FROM events WHERE id = ?", UUID.class, eventId));

		updateGame(eventId, free).andExpect(status().isOk());
		assertEquals(free, jdbc.queryForObject("SELECT game_id FROM events WHERE id = ?", UUID.class, eventId));
	}

	private ResultActions updateGame(UUID eventId, UUID gameId) throws Exception {
		String body = "{\"title\":\"Bahar Turnuvası\",\"description\":\"Eleme usulü.\",\"gameId\":\"" + gameId
				+ "\",\"startsAt\":\"" + future() + "\",\"endsAt\":\"" + future().plusSeconds(10_800) + "\"}";
		return mvc.perform(put("/api/v1/event/events/" + eventId).contentType(MediaType.APPLICATION_JSON).content(body)
				.header("Authorization", "Bearer " + AuthTestSupport.userToken(ORGANIZER, "PLAYER")));
	}

	@Test
	void prepareAndNewWriteNeverBothSucceedUnderRace() throws Exception {
		try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
			for (int round = 0; round < 25; round++) {
				jdbc.update("DELETE FROM game_identity_operations");
				jdbc.update("DELETE FROM events");
				UUID source = UUID.randomUUID();
				UUID target = UUID.randomUUID();
				UUID operation = UUID.randomUUID();
				var start = new CountDownLatch(1);
				var write = pool.submit(() -> {
					start.await();
					try {
						writer.save(event(source));
						return true;
					} catch (GameIdentityException _) {
						return false;
					}
				});
				var prepare = pool.submit(() -> {
					start.await();
					return mvc.perform(post(BASE + operation + "/prepare").contentType(MediaType.APPLICATION_JSON)
							.header("Authorization", "Bearer " + token(claims("game-identity:prepare")))
							.content(body(1, "REASSIGN", source, target))).andReturn().getResponse().getStatus() == 200;
				});
				start.countDown();
				boolean written = write.get(15, TimeUnit.SECONDS);
				boolean prepared = prepare.get(15, TimeUnit.SECONDS);
				assertFalse(written && prepared, "Yazma ve hazırlama birlikte başarılı olamaz (tur " + round + ").");
				assertTrue(written || prepared, "İkisi de başarısız olamaz; yazma ya sayıldı ya engellendi (tur " + round + ").");
			}
		}
	}

	@Test
	void twoConcurrentPreparesOnTheSameGameYieldExactlyOnePrepared() throws Exception {
		try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
			for (int round = 0; round < 15; round++) {
				jdbc.update("DELETE FROM game_identity_operations");
				UUID shared = UUID.randomUUID();
				var start = new CountDownLatch(1);
				var first = pool.submit(() -> prepareStatus(start, UUID.randomUUID(), shared, UUID.randomUUID()));
				var second = pool.submit(() -> prepareStatus(start, UUID.randomUUID(), UUID.randomUUID(), shared));
				start.countDown();
				int a = first.get(15, TimeUnit.SECONDS);
				int b = second.get(15, TimeUnit.SECONDS);
				assertEquals(List.of(200, 409), List.of(Math.min(a, b), Math.max(a, b)), "Tur " + round);
				assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM game_identity_operations WHERE state = 'PREPARED'",
						Integer.class));
			}
		}
	}

	private int prepareStatus(CountDownLatch start, UUID operation, UUID source, UUID target) throws Exception {
		start.await();
		return mvc.perform(post(BASE + operation + "/prepare").contentType(MediaType.APPLICATION_JSON)
				.header("Authorization", "Bearer " + token(claims("game-identity:prepare")))
				.content(body(1, "REASSIGN", source, target))).andReturn().getResponse().getStatus();
	}

	// ---- Kurtarma ----

	@Test
	void recoveryNeverReleasesTheBlockWithoutAConfirmedMatchingDecision() throws Exception {
		UUID operation = UUID.randomUUID();
		prepare(operation, "REASSIGN", SOURCE, TARGET).andExpect(status().isOk());
		// PENDING / 404 / erişilemez / Auth erişilemez: port boş döner.
		assertEquals(0, resolver.resolveOpenOperations());
		assertTrue(blocked(SOURCE) && blocked(TARGET));
		// Gövde uyuşmazlığı, bu servisi içermeyen katılımcı listesi ve başka operasyon kimliği engeli kaldırmaz.
		when(game.decision(operation)).thenReturn(Optional.of(new GameDecision(operation, "SPLIT", SOURCE, TARGET,
				List.of("event-service"), "ABORTED", 1)));
		assertEquals(0, resolver.resolveOpenOperations());
		when(game.decision(operation)).thenReturn(Optional.of(new GameDecision(operation, "REASSIGN", SOURCE, TARGET,
				List.of("review-service"), "ABORTED", 1)));
		assertEquals(0, resolver.resolveOpenOperations());
		when(game.decision(operation)).thenReturn(Optional.of(new GameDecision(UUID.randomUUID(), "REASSIGN", SOURCE,
				TARGET, List.of("event-service"), "ABORTED", 1)));
		assertEquals(0, resolver.resolveOpenOperations());
		assertTrue(blocked(SOURCE));
	}

	@Test
	void recoveryAppliesGamesAbortAndCommitDecisions() throws Exception {
		UUID aborted = UUID.randomUUID();
		UUID committed = UUID.randomUUID();
		UUID otherSource = UUID.randomUUID();
		UUID otherTarget = UUID.randomUUID();
		prepare(aborted, "REASSIGN", SOURCE, TARGET).andExpect(status().isOk());
		prepare(committed, "SPLIT", otherSource, otherTarget).andExpect(status().isOk());
		when(game.decision(aborted)).thenReturn(Optional.of(new GameDecision(aborted, "REASSIGN", SOURCE, TARGET,
				List.of("event-service", "lfp-service"), "ABORTED", 2)));
		when(game.decision(committed)).thenReturn(Optional.of(new GameDecision(committed, "SPLIT", otherSource,
				otherTarget, List.of("event-service"), "COMMITTED", 1)));
		assertEquals(2, resolver.resolveOpenOperations());
		assertFalse(blocked(SOURCE) || blocked(TARGET) || blocked(otherSource) || blocked(otherTarget));
		read(aborted).andExpect(jsonPath("$.state").value("ABORTED")).andExpect(jsonPath("$.decisionVersion").value(2));
		read(committed).andExpect(jsonPath("$.state").value("COMMITTED"));
		assertEquals(0, resolver.resolveOpenOperations(), "Terminal kayıtlar yeniden sorgulanmaz.");
		// Yinelenen karar güvenlidir: aynı karar tekrar iletilebilir.
		finish(aborted, "ABORTED", SOURCE, TARGET, 2).andExpect(status().isOk());
	}

	@Test
	void preparedStateSurvivesAParticipantRestartBecauseItIsDurable() throws Exception {
		UUID operation = UUID.randomUUID();
		prepare(operation, "REASSIGN", SOURCE, TARGET).andExpect(status().isOk());
		// Süreç yeniden başladığında bellekte hiçbir şey yoktur; engel yalnız tablodan okunur.
		assertTrue(blocked(SOURCE));
		var sourceEvent = event(SOURCE);
		assertThrows(GameIdentityException.class, () -> writer.save(sourceEvent));
		assertEquals(0, resolver.resolveOpenOperations(), "Karar yoksa çözücü hiçbir şeyi kaldırmaz.");
		assertTrue(blocked(SOURCE));
	}

	// ---- Yardımcılar ----

	private static Instant future() {
		return Instant.now().plusSeconds(86_400);
	}

	private static Event event(UUID gameId) {
		return Event.schedule(ORGANIZER, EventType.TOURNAMENT, Event.Options.forGame(gameId), "Bahar Turnuvası", "Eleme usulü.",
				new Event.Period(future(), future().plusSeconds(10_800)), Instant.now());
	}

	private boolean blocked(UUID gameId) {
		return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM game_identity_operations WHERE state = 'PREPARED'"
				+ " AND (source_game_id = ? OR target_game_id = ?))", Boolean.class, gameId, gameId));
	}

	private ResultActions prepare(UUID operation, String kind, UUID source, UUID target) throws Exception {
		return call(post(BASE + operation + "/prepare"), "game-identity:prepare", body(1, kind, source, target));
	}

	private ResultActions finish(UUID operation, String decision, UUID source, UUID target, int version) throws Exception {
		return call(post(BASE + operation + "/finalize"), "game-identity:finalize",
				finalizeBody("REASSIGN", source, target, decision, version));
	}

	private ResultActions read(UUID operation) throws Exception {
		return call(get(BASE + operation), "game-identity:read", null);
	}

	private ResultActions call(MockHttpServletRequestBuilder request, String scope, String json) throws Exception {
		return send(request, claims(scope), json);
	}

	private ResultActions send(MockHttpServletRequestBuilder request, JWTClaimsSet.Builder claims, String json) throws Exception {
		request.header("Authorization", "Bearer " + token(claims));
		if (json != null) {
			request.contentType(MediaType.APPLICATION_JSON).content(json);
		}
		return mvc.perform(request);
	}

	private static String body(Integer contractVersion, String kind, UUID source, UUID target) {
		return "{" + (contractVersion == null ? "" : "\"contractVersion\":" + contractVersion + ",")
				+ (kind == null ? "" : "\"kind\":\"" + kind + "\",")
				+ (source == null ? "" : "\"sourceGameId\":\"" + source + "\",") + "\"targetGameId\":\"" + target + "\"}";
	}

	private static String finalizeBody(String kind, UUID source, UUID target, String decision, int version) {
		return "{\"contractVersion\":1,\"kind\":\"" + kind + "\",\"sourceGameId\":\"" + source + "\",\"targetGameId\":\""
				+ target + "\",\"decision\":\"" + decision + "\",\"decisionVersion\":" + version + "}";
	}

	private static String token(JWTClaimsSet.Builder claims) {
		return AuthTestSupport.sign(AuthTestSupport.SIGNING_KEY, AuthTestSupport.serviceType(), claims.build());
	}

	private static JWTClaimsSet.Builder claims(String scope) {
		Instant now = Instant.now();
		var builder = new JWTClaimsSet.Builder().issuer("ltz-auth").audience("event-service").subject("svc:game-service")
				.issueTime(Date.from(now)).notBeforeTime(Date.from(now)).expirationTime(Date.from(now.plusSeconds(30)))
				.jwtID(UUID.randomUUID().toString());
		return scope == null ? builder : builder.claim("scope", scope);
	}
}
