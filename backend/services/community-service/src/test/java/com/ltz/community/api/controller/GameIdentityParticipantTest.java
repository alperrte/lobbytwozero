package com.ltz.community.api.controller;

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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

import com.ltz.community.AuthTestSupport;
import com.ltz.community.application.port.GameIdentityDecisionPort;
import com.ltz.community.application.port.GameIdentityDecisionPort.GameDecision;
import com.ltz.community.application.service.AccountErasureService;
import com.ltz.community.application.service.GameIdentityDecisionResolver;
import com.ltz.community.application.service.GameLinkedWriter;
import com.ltz.community.domain.entity.Forum;
import com.ltz.community.domain.entity.Post;
import com.ltz.community.domain.enums.GameContentType;
import com.ltz.community.domain.exception.GameIdentityException;
import com.ltz.community.infrastructure.persistence.GameContentQuotaAdapter;
import com.ltz.community.infrastructure.persistence.PostgreSqlIntegrationTest;
import com.nimbusds.jwt.JWTClaimsSet;

/**
 * GAME-26 katılımcı sözleşmesi: gerçek PostgreSQL/Flyway, gerçek güvenlik zinciri (imza/JWKS/audience/subject/scope) ve gerçek
 * yazma engeli. Game'e giden karar sorgusu {@link GameIdentityDecisionPort} sahte nesnesidir (gerçek HTTP istemcisi ayrı testtedir).
 */
@SpringBootTest(properties = { "logging.level.root=WARN", "ltz.community.game-identity.resolver.enabled=false",
		"ltz.community.game-identity.resolver.grace=PT0S" })
class GameIdentityParticipantTest extends PostgreSqlIntegrationTest {

	private static final String BASE = "/internal/v1/game-identity/operations/";
	private static final UUID SOURCE = UUID.fromString("10000000-0000-4000-8000-000000000001");
	private static final UUID TARGET = UUID.fromString("10000000-0000-4000-8000-000000000002");

	@Autowired
	private WebApplicationContext context;
	@Autowired
	private JdbcTemplate jdbc;
	@Autowired
	private GameLinkedWriter writer;
	@Autowired
	private GameContentQuotaAdapter contentWriter;
	@Autowired
	private AccountErasureService erasure;
	@Autowired
	private GameIdentityDecisionResolver resolver;
	@MockitoBean
	private GameIdentityDecisionPort game;
	private MockMvc mvc;

	@DynamicPropertySource
	static void properties(DynamicPropertyRegistry registry) {
		registry.add("ltz.community.auth.jwks-uri", AuthTestSupport::jwksUri);
	}

	@BeforeEach
	void clean() {
		jdbc.execute("truncate table game_identity_operations, forums, posts cascade");
		reset(game);
		when(game.decision(any())).thenReturn(Optional.empty());
		mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
	}

	/** Bu sınıf kalıcı (işlem dışı) veri yazar; diğer entegrasyon testlerinin boş tablo varsayımını bozmamak için temizler. */
	@AfterEach
	void removeData() {
		jdbc.execute("truncate table game_identity_operations, forums, posts cascade");
	}

	private Post newPost(UUID gameId) {
		return writer.savePost(Post.publish(UUID.randomUUID(), "Gönderi metni", gameId, Instant.now()));
	}

	private long references() {
		return jdbc.queryForObject("select (select count(*) from posts) + (select count(*) from forums)", Long.class);
	}

	// ---- HTTP sözleşmesi ----

	@Test
	void prepareWithoutReferencesBlocksAndIsIdempotent() throws Exception {
		UUID operation = UUID.randomUUID();
		for (int attempt = 0; attempt < 2; attempt++) {
			prepare(operation, "REASSIGN", SOURCE, TARGET).andExpect(status().isOk())
					.andExpect(jsonPath("$.participant").value("community-service"))
					.andExpect(jsonPath("$.state").value("PREPARED")).andExpect(jsonPath("$.references.length()").value(2))
					.andExpect(jsonPath("$.references[0].count").value(0)).andExpect(jsonPath("$.references[1].count").value(0));
		}
		assertEquals(1, jdbc.queryForObject("select count(*) from game_identity_operations", Integer.class));
		read(operation).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("PREPARED"));
	}

	@Test
	void existingReferenceOnEitherGameIsRejectedAndRecorded() throws Exception {
		newPost(TARGET);
		UUID operation = UUID.randomUUID();
		prepare(operation, "REASSIGN", SOURCE, TARGET).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("GAME_REFERENCES_EXIST"));
		read(operation).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("REJECTED"))
				.andExpect(jsonPath("$.references[1].count").value(1));
		assertFalse(blocked(SOURCE) || blocked(TARGET), "Reddeden katılımcıda gereksiz engel kalmamalı.");
		newPost(SOURCE); // engel yok
		finish(operation, "ABORTED", SOURCE, TARGET, 1).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("ABORTED"));
	}

	@Test
	void hiddenDeletedPostsAndForumsStillCountAsReferences() throws Exception {
		Post deleted = newPost(SOURCE);
		deleted.markDeleted(Instant.now());
		writer.savePost(deleted);
		assertEquals(1, jdbc.queryForObject("select count(*) from posts where game_id = ? and status = 'DELETED'", Integer.class, SOURCE));
		prepare(UUID.randomUUID(), "SPLIT", SOURCE, TARGET).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("GAME_REFERENCES_EXIST"));
		writer.saveForum(Forum.open(UUID.randomUUID(), TARGET, "hedef-forum", "Hedef forum", null, Instant.now()));
		jdbc.update("update forums set status = 'HIDDEN' where game_id = ?", TARGET);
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
		finish(operation, "ABORTED", SOURCE, TARGET, 1).andExpect(status().isOk()); // tekrar aynı terminal sonuç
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
		send(post(BASE + operation + "/prepare"), AuthTestSupport.serviceToken("svc:review-service", "game-identity:prepare", c -> c), json)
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
	void everyReferenceCreatingPathIsRefusedUntilTheDecisionAndUnrelatedGamesAreFree() throws Exception {
		UUID operation = UUID.randomUUID();
		prepare(operation, "REASSIGN", SOURCE, TARGET).andExpect(status().isOk());
		int slug = 0;
		for (UUID blocked : List.of(SOURCE, TARGET)) {
			String forumSlug = "forum-" + slug++;
			Post unlinked = newPost(null);
			for (Runnable path : List.<Runnable>of(() -> newPost(blocked),
					() -> writer.saveForum(Forum.open(UUID.randomUUID(), blocked, forumSlug, "Forum", null, Instant.now())),
					() -> {
						unlinked.linkGame(blocked, Instant.now());
						writer.savePost(unlinked);
					},
					() -> contentWriter.saveWithinQuota(Post.publishGameContent(UUID.randomUUID(), blocked, GameContentType.GUIDES,
							"Başlık", "Rehber metni", Instant.now()), Instant.now().minusSeconds(3600), 10))) {
				var error = assertThrows(GameIdentityException.class, path::run);
				assertEquals(409, error.status());
				assertEquals("GAME_IDENTITY_OPERATION_IN_PROGRESS", error.code());
			}
		}
		assertEquals(2, references(), "Yalnız oyunsuz gönderiler kalmalı; engelli oyuna hiçbir kayıt yazılmamalı.");
		assertEquals(0, jdbc.queryForObject("select count(*) from posts where game_id is not null", Integer.class));
		newPost(UUID.randomUUID()); // ilgisiz oyun serbest
		finish(operation, "ABORTED", SOURCE, TARGET, 1).andExpect(status().isOk());
		newPost(SOURCE);
		assertEquals(1, jdbc.queryForObject("select count(*) from posts where game_id = ?", Integer.class, SOURCE));
	}

	@Test
	void referenceReducingPathsAreNotBlockedByAnOpenOperation() throws Exception {
		UUID user = UUID.randomUUID();
		UUID unrelated = UUID.randomUUID();
		writer.savePost(Post.publish(user, "Silinecek gönderi", unrelated, Instant.now()));
		prepare(UUID.randomUUID(), "REASSIGN", SOURCE, TARGET).andExpect(status().isOk());
		erasure.erase(user); // hesap silme referansları azaltır ve açık operasyonda da çalışır
		assertEquals(0, jdbc.queryForObject("select count(*) from posts where author_id = ?", Integer.class, user));
		assertTrue(blocked(SOURCE), "Silme işlemleri engeli kaldırmamalı.");
	}

	@Test
	void prepareAndNewWriteNeverBothSucceedUnderRace() throws Exception {
		try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
			for (int round = 0; round < 25; round++) {
				jdbc.execute("truncate table game_identity_operations, forums, posts cascade");
				UUID source = UUID.randomUUID();
				UUID target = UUID.randomUUID();
				UUID operation = UUID.randomUUID();
				var start = new CountDownLatch(1);
				var write = pool.submit(() -> {
					start.await();
					try {
						newPost(source);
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

	@Test
	void recoveryNeverReleasesTheBlockWithoutAConfirmedMatchingDecision() throws Exception {
		UUID operation = UUID.randomUUID();
		prepare(operation, "REASSIGN", SOURCE, TARGET).andExpect(status().isOk());
		// PENDING / 404 / erişilemez: port boş döner.
		assertEquals(0, resolver.resolveOpenOperations());
		assertTrue(blocked(SOURCE) && blocked(TARGET));
		// Gövde uyuşmazlığı, bu servisi içermeyen katılımcı listesi ve başka operasyon kimliği engeli kaldırmaz.
		when(game.decision(operation)).thenReturn(Optional.of(new GameDecision(operation, "SPLIT", SOURCE, TARGET,
				List.of("community-service"), "ABORTED", 1)));
		assertEquals(0, resolver.resolveOpenOperations());
		when(game.decision(operation)).thenReturn(Optional.of(new GameDecision(operation, "REASSIGN", SOURCE, TARGET,
				List.of("library-service"), "ABORTED", 1)));
		assertEquals(0, resolver.resolveOpenOperations());
		when(game.decision(operation)).thenReturn(Optional.of(new GameDecision(UUID.randomUUID(), "REASSIGN", SOURCE, TARGET,
				List.of("community-service"), "ABORTED", 1)));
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
				List.of("community-service", "library-service"), "ABORTED", 2)));
		when(game.decision(committed)).thenReturn(Optional.of(new GameDecision(committed, "SPLIT", otherSource, otherTarget,
				List.of("community-service"), "COMMITTED", 1)));
		// updated_at veritabanı saatiyle yazılır, eşik JVM saatiyle hesaplanır; Docker saati birkaç ms öndeyse az önce
		// hazırlanan operasyon "henüz açık değil" sayılırdı. Kayıtları geçmişe alarak test saat farkından bağımsız olur.
		jdbc.update("update game_identity_operations set updated_at = updated_at - interval '1 minute'");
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
