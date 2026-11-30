package com.ltz.content.api.controller;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.ltz.content.AuthTestSupport;
import com.ltz.content.application.service.AccountErasureService;
import com.ltz.content.application.service.ContentModerationService;
import com.ltz.content.application.service.InboundEventService;
import com.ltz.content.infrastructure.security.ProblemDetailSecurityHandler;
import com.ltz.content.infrastructure.security.SecurityConfig;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jwt.JWTClaimsSet;

/**
 * {@code DELETE /internal/v1/accounts/{accountId}}: gerçek RS256 imzalı token'lar ve yerel JWKS ile. Geçerli token
 * Auth'un {@code ServiceTokenIssuer} biçimindedir ({@code typ=svc+jwt}, {@code kid}, tek {@code aud}, 30 sn ömür,
 * {@code jti}, {@code scope=account:erase}, {@code account_id}). Diğer her istek silme servisine ulaşmadan reddedilir.
 */
@WebMvcTest(controllers = { AccountErasureController.class, InternalEventController.class,
		ContentModerationController.class })
@Import({ SecurityConfig.class, ProblemDetailSecurityHandler.class })
class AccountErasureControllerTest {

	private static final UUID ACCOUNT = UUID.fromString("0198a3c2-7b1e-7d44-9a55-3f1c2b4d5e66");
	private static final UUID OTHER_ACCOUNT = UUID.fromString("0198a3c2-8c2f-7d44-9a55-3f1c2b4d5e66");
	private static final String URL = "/internal/v1/accounts/" + ACCOUNT;
	private static final JOSEObjectType SERVICE_TYPE = new JOSEObjectType("svc+jwt");

	@DynamicPropertySource
	static void authProperties(DynamicPropertyRegistry registry) {
		registry.add("ltz.content.auth.jwks-uri", AuthTestSupport::jwksUri);
	}

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private AccountErasureService erasureService;

	@MockitoBean
	private InboundEventService inboundEventService;

	@MockitoBean
	private ContentModerationService moderationService;

	/** Auth'un ürettiği biçimde silme claim'leri; testler yalnız bozmak istedikleri alanı değiştirir. */
	private static JWTClaimsSet.Builder erasureClaims() {
		Instant now = Instant.now();
		return new JWTClaimsSet.Builder()
				.issuer(AuthTestSupport.ISSUER)
				.subject("svc:auth-service")
				.audience(List.of(AuthTestSupport.SERVICE_AUDIENCE))
				.issueTime(Date.from(now))
				.notBeforeTime(Date.from(now))
				.expirationTime(Date.from(now.plusSeconds(30)))
				.jwtID(UUID.randomUUID().toString())
				.claim("scope", "account:erase")
				.claim("account_id", ACCOUNT.toString());
	}

	private static String token(UnaryOperator<JWTClaimsSet.Builder> change) {
		return AuthTestSupport.sign(AuthTestSupport.SIGNING_KEY, SERVICE_TYPE, change.apply(erasureClaims()).build());
	}

	private static String validToken() {
		return token(claims -> claims);
	}

	private ResultActions erase(String url, String token) throws Exception {
		var request = delete(url);
		if (token != null) {
			request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
		}
		return mockMvc.perform(request);
	}

	private void assertRejected(int expectedStatus, String token) throws Exception {
		erase(URL, token).andExpect(status().is(expectedStatus))
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
		verifyNoInteractions(erasureService);
	}

	// ------------------------------------------------------------------ başarı ve hata yanıtı

	@Test
	void anAuthShapedTokenErasesTheAccountAndReturnsNoContent() throws Exception {
		erase(URL, validToken()).andExpect(status().isNoContent()).andExpect(content().string(""));

		verify(erasureService).erase(ACCOUNT);
	}

	@Test
	void aFailedErasureIsNeverConfirmed() throws Exception {
		doThrow(new DataAccessResourceFailureException("db host secret")).when(erasureService).erase(ACCOUNT);

		erase(URL, validToken()).andExpect(status().isInternalServerError())
				.andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("secret"))));
	}

	@Test
	void aMalformedAccountIdIsABadRequest() throws Exception {
		erase("/internal/v1/accounts/not-a-uuid", validToken()).andExpect(status().isBadRequest());

		verifyNoInteractions(erasureService);
	}

	// ------------------------------------------------------------------ 403: geçerli token, yetkisiz çağrı

	@Test
	void onlyAuthServiceMayErase() throws Exception {
		assertRejected(403, token(claims -> claims.subject("svc:admin-service")));
	}

	@Test
	void theTokenMustBeBoundToTheAccountInThePath() throws Exception {
		assertRejected(403, token(claims -> claims.claim("account_id", OTHER_ACCOUNT.toString())));
		assertRejected(403, token(claims -> claims.claim("account_id", null)));
	}

	@Test
	void theErasureScopeIsRequired() throws Exception {
		assertRejected(403, token(claims -> claims.claim("scope", "events:ingest")));
		assertRejected(403, token(claims -> claims.claim("scope", null)));
		// Rol claim'i servis token'ından yetki üretmez.
		assertRejected(403, token(claims -> claims.claim("scope", null).claim("roles", List.of("ADMIN"))));
	}

	// ------------------------------------------------------------------ 401: geçersiz token

	@Test
	void anonymousAndUserTokensAreUnauthorized() throws Exception {
		assertRejected(401, null);
		assertRejected(401, AuthTestSupport.userToken(ACCOUNT, "ADMIN"));
		// Servis claim'leri doğru olsa da typ kullanıcı token'ıysa reddedilir.
		assertRejected(401,
				AuthTestSupport.sign(AuthTestSupport.SIGNING_KEY, AuthTestSupport.accessType(), erasureClaims().build()));
	}

	@Test
	void wrongIssuerOrAudienceIsUnauthorized() throws Exception {
		assertRejected(401, token(claims -> claims.issuer("someone-else")));
		assertRejected(401, token(claims -> claims.audience("social-service")));
		assertRejected(401, token(claims -> claims.audience(AuthTestSupport.USER_AUDIENCE)));
	}

	@Test
	void expiredLongLivedOrIncompleteTokensAreUnauthorized() throws Exception {
		Instant now = Instant.now();
		assertRejected(401, token(claims -> claims.issueTime(Date.from(now.minusSeconds(120)))
				.notBeforeTime(Date.from(now.minusSeconds(120))).expirationTime(Date.from(now.minusSeconds(60)))));
		assertRejected(401, token(claims -> claims.expirationTime(Date.from(now.plusSeconds(120)))));
		assertRejected(401, token(claims -> claims.jwtID(null)));
		assertRejected(401, token(claims -> claims.issueTime(null)));
		assertRejected(401, token(claims -> claims.expirationTime(null)));
		assertRejected(401, token(claims -> claims.subject("auth-service")));
	}

	@Test
	void unsignedHmacAndUnknownKeyTokensAreUnauthorized() throws Exception {
		assertRejected(401, AuthTestSupport.unsignedToken(erasureClaims().build()));
		assertRejected(401, AuthTestSupport.hs256Token(erasureClaims().build(), SERVICE_TYPE));
		assertRejected(401, AuthTestSupport.sign(AuthTestSupport.generateKey("unknown-key"), SERVICE_TYPE,
				erasureClaims().build()));
	}

	// ------------------------------------------------------------------ yüzey sınırları

	@Test
	void theErasureTokenOpensNothingElse() throws Exception {
		String bearer = "Bearer " + validToken();

		mockMvc.perform(get(URL).header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isForbidden());
		mockMvc.perform(delete(URL + "/extra").header(HttpHeaders.AUTHORIZATION, bearer))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/internal/events").header(HttpHeaders.AUTHORIZATION, bearer)
				.contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
		// Servis token'ı kullanıcı uçlarında geçmez.
		mockMvc.perform(get("/api/v1/content/moderation/contents/" + OTHER_ACCOUNT + "/actions")
				.header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isUnauthorized());

		verifyNoInteractions(erasureService, inboundEventService, moderationService);
	}
}
