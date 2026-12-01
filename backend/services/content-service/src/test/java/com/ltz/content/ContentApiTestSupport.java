package com.ltz.content;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.StreamSupport;

import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.ltz.content.infrastructure.persistence.PostgreSqlIntegrationTest;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Gerçek HTTP portu, güvenlik zinciri ve PostgreSQL üzerinde çalışan testlerin ortak yardımcıları. Yalnız Auth yerine
 * yerel JWKS sunucusu ve Auth'un token biçiminde imzalanan test token'ları vardır.
 */
public abstract class ContentApiTestSupport extends PostgreSqlIntegrationTest {

	protected static final String CONTENTS = "/api/v1/content/contents";
	protected static final String MINE = "/api/v1/content/me/contents";

	@DynamicPropertySource
	static void authProperties(DynamicPropertyRegistry registry) {
		registry.add("ltz.content.auth.jwks-uri", AuthTestSupport::jwksUri);
	}

	@LocalServerPort
	private int port;

	@Autowired
	protected JdbcTemplate jdbc;

	private final HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();

	protected final JsonMapper json = JsonMapper.builder().build();

	private final List<UUID> authors = new ArrayList<>();

	protected record Reply(int status, JsonNode body, HttpResponse<String> raw) {

		public String text(String field) {
			return body.get(field).asString();
		}
	}

	/** İçeriği temizlenecek yeni bir hesap kimliği; denetim kayıtları sonradan silinemediği için kalır. */
	protected UUID newAccount() {
		UUID account = UUID.randomUUID();
		authors.add(account);
		return account;
	}

	@AfterEach
	void removeCreatedContent() {
		authors.forEach(author -> jdbc.update("delete from contents where author_id = ?", author));
		authors.clear();
	}

	protected static String token(UUID account, String... roles) {
		return AuthTestSupport.userToken(account, roles);
	}

	protected Reply call(String method, String path, String token, String body)
			throws IOException, InterruptedException {
		return send(method, path, token, "application/json",
				body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
	}

	protected Reply send(String method, String path, String token, String contentType, HttpRequest.BodyPublisher body)
			throws IOException, InterruptedException {
		HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
				.method(method, body);
		if (body.contentLength() != 0) {
			request.header("Content-Type", contentType);
		}
		if (token != null) {
			request.header("Authorization", "Bearer " + token);
		}
		HttpResponse<String> response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
		String text = response.body();
		return new Reply(response.statusCode(), text.isBlank() || !text.startsWith("{") && !text.startsWith("[") ? null
				: json.readTree(text), response);
	}

	/** Görsel yükleme; alternatif metinler null ise gönderilmez. */
	protected Reply upload(String contentId, String token, byte[] image, String altTr, String altEn)
			throws IOException, InterruptedException {
		String boundary = "ltz" + UUID.randomUUID().toString().replace("-", "");
		java.io.ByteArrayOutputStream body = new java.io.ByteArrayOutputStream();
		body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"a.png\"\r\n"
				+ "Content-Type: image/png\r\n\r\n").getBytes(StandardCharsets.UTF_8));
		body.write(image);
		for (String[] field : new String[][] { { "altTr", altTr }, { "altEn", altEn } }) {
			if (field[1] != null) {
				body.write(("\r\n--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + field[0]
						+ "\"\r\nContent-Type: text/plain; charset=UTF-8\r\n\r\n" + field[1]).getBytes(StandardCharsets.UTF_8));
			}
		}
		body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
		return send("POST", CONTENTS + "/" + contentId + "/images", token,
				"multipart/form-data; boundary=" + boundary, HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()));
	}

	protected static String draftBody(String type) {
		// Başlık benzersizdir: mükerrer paylaşım kuralı (CONT-18) testleri birbirine karıştırmasın.
		return """
				{"type":"%s","title":"Test %s","summary":"Ozet",
				 "body":"Yayin kurallarini karsilayacak kadar uzun bir govde metni."}""".formatted(type, UUID.randomUUID());
	}

	protected String draft(String token, String type) throws IOException, InterruptedException {
		Reply reply = call("POST", CONTENTS, token, draftBody(type));
		assertThat(reply.status()).isEqualTo(201);
		return reply.text("id");
	}

	protected String published(String token, String type) throws IOException, InterruptedException {
		String id = draft(token, type);
		assertThat(call("POST", CONTENTS + "/" + id + "/publish", token, null).status()).isEqualTo(200);
		return id;
	}

	protected static List<JsonNode> items(Reply page) {
		assertThat(page.status()).isEqualTo(200);
		return StreamSupport.stream(page.body().get("items").spliterator(), false).toList();
	}

	protected static List<String> ids(Reply page) {
		return items(page).stream().map(item -> item.get("id").asString()).toList();
	}

	/** Auth'un hesap silme çağrısı biçiminde ({@code svc:auth-service}, hesaba bağlı) silme isteği. */
	protected int erase(UUID account) throws IOException, InterruptedException {
		java.time.Instant now = java.time.Instant.now();
		String bearer = AuthTestSupport.sign(AuthTestSupport.SIGNING_KEY,
				new com.nimbusds.jose.JOSEObjectType("svc+jwt"),
				new com.nimbusds.jwt.JWTClaimsSet.Builder()
						.issuer(AuthTestSupport.ISSUER)
						.subject("svc:auth-service")
						.audience(List.of(AuthTestSupport.SERVICE_AUDIENCE))
						.issueTime(java.util.Date.from(now))
						.notBeforeTime(java.util.Date.from(now))
						.expirationTime(java.util.Date.from(now.plusSeconds(30)))
						.jwtID(UUID.randomUUID().toString())
						.claim("scope", "account:erase")
						.claim("account_id", account.toString())
						.build());
		return call("DELETE", "/internal/v1/accounts/" + account, bearer, null).status();
	}

	/** Bir içeriğin denetim kayıtları, "işlem:aktör" biçiminde ve işlem sırasıyla. */
	protected List<String> auditTrail(String contentId) {
		return jdbc.queryForList(
				"select action || ':' || actor_id from audit_logs where target_id = ? order by created_at, action",
				String.class, UUID.fromString(contentId));
	}
}
