package com.ltz.content.infrastructure.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** GAME-26: Auth client-credentials istemcisi; başarısızlık her zaman "token yok"tur ve token yenilenene kadar önbellekten verilir. */
class AuthServiceTokenClientTest {

	private static final String URL = "http://auth.test/internal/v1/service-tokens";
	private static final String SCOPE = "game-identity:decision:read";

	private static String body(String scope, long expiresIn) {
		return "{\"accessToken\":\"opaque\",\"tokenType\":\"Bearer\",\"expiresIn\":" + expiresIn + ",\"scope\":\"" + scope + "\"}";
	}

	private static final class MutableClock extends Clock {
		private Instant now = Instant.parse("2026-12-11T10:00:00Z");

		@Override
		public ZoneOffset getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(java.time.ZoneId zone) {
			return this;
		}

		@Override
		public Instant instant() {
			return now;
		}
	}

	private record Fixture(MockRestServiceServer server, AuthServiceTokenClient client, MutableClock clock) { }

	private static Fixture fixture(String baseUrl, String secret) {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		MutableClock clock = new MutableClock();
		return new Fixture(server, new AuthServiceTokenClient(builder, baseUrl, "/internal/v1/service-tokens", "content-service",
				secret, clock), clock);
	}

	@Test
	void disabledWithoutSecretOrBaseUrlAndNeverCallsOut() {
		assertFalse(fixture("http://auth.test", "").client().configured());
		assertFalse(fixture("http://auth.test", "  ").client().configured());
		assertFalse(fixture("", "secret-for-test").client().configured());
		assertTrue(fixture("http://auth.test", "").client().token("game-service", SCOPE).isEmpty());
	}

	@Test
	void invalidAudienceOrMissingScopeYieldsNoToken() {
		Fixture f = fixture("http://auth.test", "secret-for-test");
		assertTrue(f.client().token("Game Service!", SCOPE).isEmpty());
		assertTrue(f.client().token(null, SCOPE).isEmpty());
		assertTrue(f.client().token("game-service", null).isEmpty());
		f.server().verify();
	}

	@Test
	void validTokenIsCachedUntilItIsAboutToExpire() {
		Fixture f = fixture("http://auth.test", "secret-for-test");
		f.server().expect(once(), requestTo(URL)).andExpect(method(HttpMethod.POST)).andExpect(jsonPath("$.audience").value("game-service"))
				.andRespond(withSuccess(body(SCOPE, 30), MediaType.APPLICATION_JSON));
		assertEquals(Optional.of("opaque"), f.client().token("game-service", SCOPE));
		assertEquals(Optional.of("opaque"), f.client().token("game-service", SCOPE)); // önbellekten, ikinci istek yok
		f.server().verify();

		f.clock().now = f.clock().now.plus(Duration.ofSeconds(25)); // 30 sn - 10 sn pay geçildi
		f.server().reset();
		f.server().expect(once(), requestTo(URL)).andRespond(withSuccess(body(SCOPE, 30), MediaType.APPLICATION_JSON));
		assertTrue(f.client().token("game-service", SCOPE).isPresent());
		f.server().verify();
	}

	@Test
	void unexpectedResponsesAreRejected() {
		for (String response : new String[] { body("other:scope", 30), body(SCOPE, 0), body(SCOPE, 3600),
				"{\"accessToken\":\"\",\"tokenType\":\"Bearer\",\"expiresIn\":30,\"scope\":\"" + SCOPE + "\"}",
				"{\"accessToken\":\"x\",\"tokenType\":\"Basic\",\"expiresIn\":30,\"scope\":\"" + SCOPE + "\"}",
				"{\"accessToken\":\"x\",\"tokenType\":\"Bearer\",\"expiresIn\":30}" }) {
			Fixture f = fixture("http://auth.test", "secret-for-test");
			f.server().expect(requestTo(URL)).andRespond(withSuccess(response, MediaType.APPLICATION_JSON));
			assertTrue(f.client().token("game-service", SCOPE).isEmpty(), response);
			f.server().verify();
		}
		Fixture failing = fixture("http://auth.test", "secret-for-test");
		failing.server().expect(requestTo(URL)).andRespond(withServerError());
		assertTrue(failing.client().token("game-service", SCOPE).isEmpty());
	}

	@Test
	void publicConstructorBuildsAnEnabledClient() {
		AuthServiceTokenClient client = new AuthServiceTokenClient(RestClient.builder(), "http://auth.test",
				"/internal/v1/service-tokens", "content-service", "secret-for-test");
		assertTrue(client.configured());
	}
}
