package com.ltz.content;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.ltz.content.infrastructure.persistence.PostgreSqlIntegrationTest;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jwt.JWTClaimsSet;

/**
 * Hesap silme akışı uçtan uca, hiçbir parça sahte değildir: gerçek HTTP portu (Auth'un {@code HttpAccountDataEraser}
 * çağrısı gibi gövdesiz {@code DELETE}, yönlendirme izlenmez), güvenlik zinciri, denetleyici, transaction ve PostgreSQL.
 * Yalnız Auth yerine yerel JWKS sunucusu ve Auth'un token biçiminde imzalanan test token'ları vardır.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AccountErasureHttpIntegrationTest extends PostgreSqlIntegrationTest {

	@DynamicPropertySource
	static void authProperties(DynamicPropertyRegistry registry) {
		registry.add("ltz.content.auth.jwks-uri", AuthTestSupport::jwksUri);
	}

	@LocalServerPort
	private int port;

	@Autowired
	private JdbcTemplate jdbc;

	private final HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();

	private static String erasureToken(UUID accountId) {
		Instant now = Instant.now();
		return AuthTestSupport.sign(AuthTestSupport.SIGNING_KEY, new JOSEObjectType("svc+jwt"), new JWTClaimsSet.Builder()
				.issuer(AuthTestSupport.ISSUER)
				.subject("svc:auth-service")
				.audience(List.of(AuthTestSupport.SERVICE_AUDIENCE))
				.issueTime(Date.from(now))
				.notBeforeTime(Date.from(now))
				.expirationTime(Date.from(now.plusSeconds(30)))
				.jwtID(UUID.randomUUID().toString())
				.claim("scope", "account:erase")
				.claim("account_id", accountId.toString())
				.build());
	}

	private int erase(UUID accountId, String token) throws IOException, InterruptedException {
		HttpRequest.Builder request = HttpRequest
				.newBuilder(URI.create("http://127.0.0.1:" + port + "/internal/v1/accounts/" + accountId))
				.DELETE();
		if (token != null) {
			request.header("Authorization", "Bearer " + token);
		}
		return client.send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
	}

	private UUID draftOf(UUID authorId) {
		UUID id = UUID.randomUUID();
		Timestamp now = Timestamp.from(Instant.now());
		jdbc.update("insert into contents (id, author_id, type, content_hash, created_at, updated_at) values (?, ?, 'NEWS', ?, ?, ?)",
				id, authorId, "a".repeat(64), now, now);
		jdbc.update("insert into content_translations (content_id, locale, title) values (?, 'tr', 'Taslak')", id);
		return id;
	}

	private int rows(UUID contentId) {
		return jdbc.queryForObject("select (select count(*) from contents where id = ?) "
				+ "+ (select count(*) from content_translations where content_id = ?)", Integer.class, contentId, contentId);
	}

	@Test
	void onlyACorrectlyBoundAuthCallErasesAndTheConfirmationIsRepeatable() throws IOException, InterruptedException {
		UUID account = UUID.randomUUID();
		UUID bystander = UUID.randomUUID();
		UUID own = draftOf(account);
		UUID foreign = draftOf(bystander);

		assertThat(erase(account, null)).isEqualTo(401);
		assertThat(erase(account, AuthTestSupport.userToken(account, "ADMIN"))).isEqualTo(401);
		assertThat(erase(account, erasureToken(bystander))).isEqualTo(403);
		assertThat(rows(own)).isEqualTo(2);

		assertThat(erase(account, erasureToken(account))).isEqualTo(204);

		assertThat(rows(own)).isZero();
		assertThat(rows(foreign)).isEqualTo(2);
		assertThat(erase(account, erasureToken(account))).isEqualTo(204);
		assertThat(erase(UUID.randomUUID(), erasureToken(account))).isEqualTo(403);
		jdbc.update("delete from contents where id = ?", foreign);
	}
}
