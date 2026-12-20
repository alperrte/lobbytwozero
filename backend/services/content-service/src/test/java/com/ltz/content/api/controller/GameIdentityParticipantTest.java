package com.ltz.content.api.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.AfterEach;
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

import com.ltz.content.AuthTestSupport;
import com.ltz.content.application.port.CurrentUserPort;
import com.ltz.content.application.port.GameCatalogPort;
import com.ltz.content.application.port.GameIdentityDecisionPort;
import com.ltz.content.application.port.GameIdentityDecisionPort.GameDecision;
import com.ltz.content.application.service.AccountErasureService;
import com.ltz.content.application.service.ContentMetadataService;
import com.ltz.content.application.service.GameIdentityDecisionResolver;
import com.ltz.content.domain.exception.GameIdentityException;
import com.ltz.content.infrastructure.persistence.PostgreSqlIntegrationTest;
import com.nimbusds.jwt.JWTClaimsSet;

/**
 * GAME-26 katılımcı sözleşmesi: gerçek PostgreSQL/Flyway, gerçek güvenlik zinciri (imza/JWKS/audience/subject/scope) ve gerçek
 * yazma engeli ({@link ContentMetadataService#linkGame}). Oturum, oyun kataloğu ve Game'e giden karar sorgusu sahtedir
 * (gerçek HTTP istemcisi ayrı testtedir).
 */
@SpringBootTest(properties = { "logging.level.root=WARN", "ltz.content.game-identity.resolver.enabled=false",
		"ltz.content.game-identity.resolver.grace=PT0S" })
class GameIdentityParticipantTest extends PostgreSqlIntegrationTest {

	private static final String BASE = "/internal/v1/game-identity/operations/";
	private static final UUID SOURCE = UUID.fromString("10000000-0000-4000-8000-000000000001");
	private static final UUID TARGET = UUID.fromString("10000000-0000-4000-8000-000000000002");
	private static final UUID AUTHOR = UUID.fromString("20000000-0000-4000-8000-000000000001");

	@Autowired
	private WebApplicationContext context;
	@Autowired
	private JdbcTemplate jdbc;
	@Autowired
	private ContentMetadataService metadata;
	@Autowired
	private AccountErasureService erasure;
	@Autowired
	private GameIdentityDecisionResolver resolver;
	@MockitoBean
	private GameIdentityDecisionPort game;
	@MockitoBean
	private CurrentUserPort currentUser;
	@MockitoBean
	private GameCatalogPort catalog;
	private MockMvc mvc;

	@DynamicPropertySource
	static void properties(DynamicPropertyRegistry registry) {
		registry.add("ltz.content.auth.jwks-uri", AuthTestSupport::jwksUri);
	}

	@BeforeEach
	void clean() {
		jdbc.execute("truncate table game_identity_operations, contents cascade");
		reset(game, currentUser, catalog);
		when(game.decision(any())).thenReturn(Optional.empty());
		when(currentUser.requireUserId()).thenReturn(AUTHOR);
		when(catalog.isAvailable(any())).thenReturn(true);
		mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
	}

	/** Bu sınıf kalıcı (işlem dışı) veri yazar; diğer entegrasyon testlerinin boş tablo varsayımını bozmamak için temizler. */
	@AfterEach
	void removeData() {
		jdbc.execute("truncate table game_identity_operations, contents cascade");
	}

	/** Oyuna bağlı (ya da {@code gameId == null} ise bağsız) taslak; {@code deleted} soft-delete işaretler. */
	private UUID content(UUID author, UUID gameId, boolean deleted) {
		UUID id = UUID.randomUUID();
		Timestamp now = Timestamp.from(Instant.now());
		jdbc.update("insert into contents (id, author_id, type, content_hash, created_at, updated_at, game_id, deleted_at)"
				+ " values (?, ?, 'NEWS', ?, ?, ?, ?, ?)", id, author, UUID.randomUUID().toString().replace("-", "")
						+ UUID.randomUUID().toString().replace("-", ""), now, now, gameId, deleted ? now : null);
		jdbc.update("insert into content_translations (content_id, locale, title) values (?, 'tr', 'Taslak')", id);
		return id;
	}

	private long references() {
		return jdbc.queryForObject("select count(*) from contents where game_id is not null", Long.class);
	}

	// ---- HTTP sözleşmesi ----

	@Test
	void prepareWithoutReferencesBlocksAndIsIdempotent() throws Exception {
		UUID operation = UUID.randomUUID();
		for (int attempt = 0; attempt < 2; attempt++) {
			prepare(operation, "REASSIGN", SOURCE, TARGET).andExpect(status().isOk())
					.andExpect(jsonPath("$.participant").value("content-service"))
					.andExpect(jsonPath("$.state").value("PREPARED")).andExpect(jsonPath("$.references.length()").value(2))
					.andExpect(jsonPath("$.references[0].count").value(0)).andExpect(jsonPath("$.references[1].count").value(0));
		}
		assertEquals(1, jdbc.queryForObject("select count(*) from game_identity_operations", Integer.class));
		read(operation).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("PREPARED"));
	}

	@Test
	void existingReferenceOnEitherGameIsRejectedAndRecorded() throws Exception {
		content(AUTHOR, TARGET, false);
		UUID operation = UUID.randomUUID();
		prepare(operation, "REASSIGN", SOURCE, TARGET).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("GAME_REFERENCES_EXIST"));
		read(operation).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("REJECTED"))
				.andExpect(jsonPath("$.references[1].count").value(1));
		assertFalse(blocked(SOURCE) || blocked(TARGET), "Reddeden katılımcıda gereksiz engel kalmamalı.");
		finish(operation, "ABORTED", SOURCE, TARGET, 1).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("ABORTED"));
	}

	@Test
	void softDeletedAndEveryStatusStillCountAsReferences() throws Exception {
		content(AUTHOR, SOURCE, true);
		prepare(UUID.randomUUID(), "SPLIT", SOURCE, TARGET).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("GAME_REFERENCES_EXIST"));
		UUID removed = content(UUID.randomUUID(), TARGET, false);
		jdbc.update("update contents set status = 'REMOVED', published_at = now(), removed_at = now(), removed_by = ?, removed_reason = 'test' where id = ?", UUID.randomUUID(), removed);
		UUID operation = UUID.randomUUID();
		prepare(operation, "REASSIGN", UUID.randomUUID(), TARGET).andExpect(status().isConflict());
		read(operation).andExpect(jsonPath("$.references[1].count").value(1));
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
		finish(operation, "ABORTED", SOURCE, TARGET, 1).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("ABORTED"));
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
		assertEquals(0, jdbc.queryForObject("select count(*) from game_identity_operations where operation_id = ?", Integer.class, unknown));

		UUID operation = UUID.randomUUID();
		prepare(operation, "REASSIGN", SOURCE, TARGET).andExpect(status().isOk());
		finish(operation, "COMMITTED", SOURCE, TARGET, 3).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("COMMITTED"));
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
		read(UUID.randomUUID()).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("GAME_IDENTITY_OPERATION_NOT_FOUND"));
	}

	@Test
	void invalidBodiesAreBadRequest() throws Exception {
		UUID operation = UUID.randomUUID();
		for (String json : List.of(body(2, "REASSIGN", SOURCE, TARGET), body(1, "MERGE", SOURCE, TARGET),
				body(1, null, SOURCE, TARGET), body(1, "REASSIGN", SOURCE, SOURCE), body(1, "REASSIGN", null, TARGET),
				"{\"contractVersion\":1,\"kind\":\"REASSIGN\",\"sourceGameId\":\"x\",\"targetGameId\":\"y\"}",
				"{\"contractVersion\":1,\"kind\":\"REASSIGN\",\"sourceGameId\":\"" + SOURCE + "\",\"targetGameId\":\"" + TARGET
						+ "\",\"extra\":1}")) {
			call(post(BASE + operation + "/prepare"), "game-identity:prepare", json).andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("INVALID_GAME_IDENTITY_OPERATION"));
		}
		call(post(BASE + "not-a-uuid/prepare"), "game-identity:prepare", body(1, "REASSIGN", SOURCE, TARGET))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_GAME_IDENTITY_OPERATION"));
		call(post(BASE + operation + "/finalize"), "game-identity:finalize", finalizeBody("REASSIGN", SOURCE, TARGET, "MAYBE", 1))
				.andExpect(status().isBadRequest());
		call(post(BASE + operation + "/finalize"), "game-identity:finalize", finalizeBody("REASSIGN", SOURCE, TARGET, "ABORTED", 0))
				.andExpect(status().isBadRequest());
		assertEquals(0, jdbc.queryForObject("select count(*) from game_identity_operations", Integer.class));
	}

	// ---- Kimlik doğrulama / yetki ----

	@Test
	void onlyGameServiceTokenWithTheExactScopeIsAccepted() throws Exception {
		UUID operation = UUID.randomUUID();
		String json = body(1, "REASSIGN", SOURCE, TARGET);
		mvc.perform(post(BASE + operation + "/prepare").contentType(MediaType.APPLICATION_JSON).content(json))
				.andExpect(status().isUnauthorized());
		// Başka servis, doğru kapsamla bile yetkisizdir.
		send(post(BASE + operation + "/prepare"), AuthTestSupport.serviceToken("svc:review-service", "game-identity:prepare"), json)
				.andExpect(status().isForbidden());
		// Yanlış / başka uç kapsamı, kapsamsız, ADMIN rolü, scp yedeği.
		for (String scope : List.of("game-identity:finalize", "game-identity:read", "game-references:read", "account:erase",
				"game-identity:decision:read")) {
			send(post(BASE + operation + "/prepare"), token(scope, c -> c), json).andExpect(status().isForbidden());
		}
		send(post(BASE + operation + "/prepare"),
				token("x", c -> c.claim("scope", null).claim("roles", List.of("ADMIN")).claim("scp", List.of("game-identity:prepare"))), json)
				.andExpect(status().isForbidden());
		// Başka hedef servis audience'ı ve kullanıcı token'ı.
		send(post(BASE + operation + "/prepare"), token("game-identity:prepare", c -> c.audience("library-service")), json)
				.andExpect(status().isUnauthorized());
		mvc.perform(post(BASE + operation + "/prepare").contentType(MediaType.APPLICATION_JSON).content(json).header("Authorization",
				"Bearer " + AuthTestSupport.userToken(UUID.randomUUID(), "ADMIN"))).andExpect(status().isUnauthorized());
		assertEquals(0, jdbc.queryForObject("select count(*) from game_identity_operations", Integer.class),
				"Reddedilen çağrı veri yazmamalı.");
		// Her uç yalnız kendi kapsamını kabul eder.
		send(post(BASE + operation + "/finalize"), token("game-identity:prepare", c -> c),
				finalizeBody("REASSIGN", SOURCE, TARGET, "ABORTED", 1)).andExpect(status().isForbidden());
		send(get(BASE + operation), token("game-identity:finalize", c -> c), null).andExpect(status().isForbidden());
	}

	// ---- Yazma engeli ----

	@Test
	void linkingAGameIsRefusedUntilTheDecisionAndUnrelatedGamesAreFree() throws Exception {
		UUID operation = UUID.randomUUID();
		prepare(operation, "REASSIGN", SOURCE, TARGET).andExpect(status().isOk());
		for (UUID blocked : List.of(SOURCE, TARGET)) {
			UUID content = content(AUTHOR, null, false);
			var error = assertThrows(GameIdentityException.class, () -> metadata.linkGame(content, blocked));
			assertEquals(409, error.status());
			assertEquals("GAME_IDENTITY_OPERATION_IN_PROGRESS", error.code());
		}
		assertEquals(0, references(), "Engelli oyuna hiçbir kayıt yazılmamalı.");
		metadata.linkGame(content(AUTHOR, null, false), UUID.randomUUID()); // ilgisiz oyun serbest
		assertEquals(1, references());
		finish(operation, "ABORTED", SOURCE, TARGET, 1).andExpect(status().isOk());
		metadata.linkGame(content(AUTHOR, null, false), SOURCE);
		assertEquals(1, jdbc.queryForObject("select count(*) from contents where game_id = ?", Integer.class, SOURCE));
	}

	@Test
	void referenceReducingPathsAreNotBlockedByAnOpenOperation() throws Exception {
		UUID user = UUID.randomUUID();
		content(user, UUID.randomUUID(), false);
		prepare(UUID.randomUUID(), "REASSIGN", SOURCE, TARGET).andExpect(status().isOk());
		erasure.erase(user); // hesap silme referansları azaltır ve açık operasyonda da çalışır
		assertEquals(0, jdbc.queryForObject("select count(*) from contents where author_id = ?", Integer.class, user));
		assertTrue(blocked(SOURCE), "Silme işlemleri engeli kaldırmamalı.");
	}

	@Test
	void prepareAndNewWriteNeverBothSucceedUnderRace() throws Exception {
		try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
			for (int round = 0; round < 25; round++) {
				jdbc.execute("truncate table game_identity_operations, contents cascade");
				UUID source = UUID.randomUUID();
				UUID target = UUID.randomUUID();
				UUID operation = UUID.randomUUID();
				UUID content = content(AUTHOR, null, false);
				var start = new CountDownLatch(1);
				var write = pool.submit(() -> {
					start.await();
					try {
						metadata.linkGame(content, source);
						return true;
					} catch (GameIdentityException _) {
						return false;
					}
				});
				var prepare = pool.submit(() -> {
					start.await();
					return mvc.perform(post(BASE + operation + "/prepare").contentType(MediaType.APPLICATION_JSON)
							.header("Authorization", "Bearer " + token("game-identity:prepare", c -> c))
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
				jdbc.execute("truncate table game_identity_operations");
				UUID shared = UUID.randomUUID();
				var start = new CountDownLatch(1);
				var first = pool.submit(() -> prepareStatus(start, UUID.randomUUID(), shared, UUID.randomUUID()));
				var second = pool.submit(() -> prepareStatus(start, UUID.randomUUID(), UUID.randomUUID(), shared));
				start.countDown();
				int a = first.get(15, TimeUnit.SECONDS);
				int b = second.get(15, TimeUnit.SECONDS);
				assertEquals(List.of(200, 409), List.of(Math.min(a, b), Math.max(a, b)), "Tur " + round);
				assertEquals(1, jdbc.queryForObject("select count(*) from game_identity_operations where state = 'PREPARED'", Integer.class));
			}
		}
	}

	private int prepareStatus(CountDownLatch start, UUID operation, UUID source, UUID target) throws Exception {
		start.await();
		return mvc.perform(post(BASE + operation + "/prepare").contentType(MediaType.APPLICATION_JSON)
				.header("Authorization", "Bearer " + token("game-identity:prepare", c -> c)).content(body(1, "REASSIGN", source, target)))
				.andReturn().getResponse().getStatus();
	}

	// ---- Kurtarma ----

	/**
	 * Açık operasyonları bekleme süresinden eski yapar. `updated_at` veritabanı saatiyle yazılır, çözücü eşiği uygulama saatiyle
	 * hesaplar; Docker/WSL saati birkaç ms ileride olabildiği için "grace=PT0S" tek başına "eski" ön koşulunu garanti etmez.
	 */
	private void ageOpenOperations() {
		jdbc.update("update game_identity_operations set updated_at = updated_at - interval '1 minute' where state = 'PREPARED'");
	}

	@Test
	void recoveryNeverReleasesTheBlockWithoutAConfirmedMatchingDecision() throws Exception {
		UUID operation = UUID.randomUUID();
		prepare(operation, "REASSIGN", SOURCE, TARGET).andExpect(status().isOk());
		ageOpenOperations();
		// PENDING / 404 / erişilemez: port boş döner.
		assertEquals(0, resolver.resolveOpenOperations());
		// Sonuç 0 "henüz eski değil" yüzünden değil, kararın gerçekten sorgulanıp onaylanmamasından gelir.
		verify(game).decision(operation);
		assertTrue(blocked(SOURCE) && blocked(TARGET));
		// Gövde uyuşmazlığı, bu servisi içermeyen katılımcı listesi ve başka operasyon kimliği engeli kaldırmaz.
		when(game.decision(operation)).thenReturn(Optional.of(new GameDecision(operation, "SPLIT", SOURCE, TARGET,
				List.of("content-service"), "ABORTED", 1)));
		assertEquals(0, resolver.resolveOpenOperations());
		when(game.decision(operation)).thenReturn(Optional.of(new GameDecision(operation, "REASSIGN", SOURCE, TARGET,
				List.of("library-service"), "ABORTED", 1)));
		assertEquals(0, resolver.resolveOpenOperations());
		when(game.decision(operation)).thenReturn(Optional.of(new GameDecision(UUID.randomUUID(), "REASSIGN", SOURCE, TARGET,
				List.of("content-service"), "ABORTED", 1)));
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
		ageOpenOperations();
		when(game.decision(aborted)).thenReturn(Optional.of(new GameDecision(aborted, "REASSIGN", SOURCE, TARGET,
				List.of("content-service", "library-service"), "ABORTED", 2)));
		when(game.decision(committed)).thenReturn(Optional.of(new GameDecision(committed, "SPLIT", otherSource, otherTarget,
				List.of("content-service"), "COMMITTED", 1)));
		assertEquals(2, resolver.resolveOpenOperations());
		assertFalse(blocked(SOURCE) || blocked(TARGET) || blocked(otherSource) || blocked(otherTarget));
		read(aborted).andExpect(jsonPath("$.state").value("ABORTED")).andExpect(jsonPath("$.decisionVersion").value(2));
		read(committed).andExpect(jsonPath("$.state").value("COMMITTED"));
		assertEquals(0, resolver.resolveOpenOperations(), "Terminal kayıtlar yeniden sorgulanmaz.");
	}

	// ---- Yardımcılar ----

	private boolean blocked(UUID gameId) {
		return Boolean.TRUE.equals(jdbc.queryForObject("select exists (select 1 from game_identity_operations where state = 'PREPARED'"
				+ " and (source_game_id = ? or target_game_id = ?))", Boolean.class, gameId, gameId));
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
		return send(request, token(scope, c -> c), json);
	}

	private ResultActions send(MockHttpServletRequestBuilder request, String token, String json) throws Exception {
		request.header("Authorization", "Bearer " + token);
		if (json != null) {
			request.contentType(MediaType.APPLICATION_JSON).content(json);
		}
		return mvc.perform(request);
	}

	private static String token(String scope, UnaryOperator<JWTClaimsSet.Builder> change) {
		return AuthTestSupport.serviceToken("svc:game-service", scope, change);
	}

	private static String body(Integer contractVersion, String kind, UUID source, UUID target) {
		return "{" + (contractVersion == null ? "" : "\"contractVersion\":" + contractVersion + ",")
				+ (kind == null ? "" : "\"kind\":\"" + kind + "\",") + (source == null ? "" : "\"sourceGameId\":\"" + source + "\",")
				+ "\"targetGameId\":\"" + target + "\"}";
	}

	private static String finalizeBody(String kind, UUID source, UUID target, String decision, int version) {
		return "{\"contractVersion\":1,\"kind\":\"" + kind + "\",\"sourceGameId\":\"" + source + "\",\"targetGameId\":\"" + target
				+ "\",\"decision\":\"" + decision + "\",\"decisionVersion\":" + version + "}";
	}
}
