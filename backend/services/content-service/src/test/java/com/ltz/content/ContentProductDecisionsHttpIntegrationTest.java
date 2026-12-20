package com.ltz.content;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.StreamSupport;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.ltz.content.infrastructure.persistence.PostgreSqlIntegrationTest;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * content-service'in ürün kararları (docs/service-docs/docs-content/decisions/) gerçek HTTP portu, güvenlik zinciri ve
 * PostgreSQL üzerinde sabitlenir: yazar yalnız kimlikle verilir, hesap durumu olayı yayını kaldırmaz, etkinlik duyurusu
 * yöneticinin mevcut uçlarla elle oluşturduğu resmî duyurudur. Yalnız Auth yerine yerel JWKS sunucusu ve Auth'un token
 * biçiminde imzalanan test token'ları vardır.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ContentProductDecisionsHttpIntegrationTest extends PostgreSqlIntegrationTest {

	private static final String CONTENTS = "/api/v1/content/contents";

	@DynamicPropertySource
	static void authProperties(DynamicPropertyRegistry registry) {
		registry.add("ltz.content.auth.jwks-uri", AuthTestSupport::jwksUri);
	}

	@LocalServerPort
	private int port;

	@Autowired
	private JdbcTemplate jdbc;

	private final HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();

	private final JsonMapper json = JsonMapper.builder().build();

	private final List<UUID> authors = new ArrayList<>();

	private record Reply(int status, JsonNode body) {
	}

	/** Paylaşılan test veritabanında iz bırakılmaz; bağlı satırlar {@code ON DELETE CASCADE} ile gider. */
	@AfterEach
	void removeCreatedContent() {
		authors.forEach(author -> jdbc.update("delete from contents where author_id = ?", author));
		authors.clear();
	}

	private UUID newAuthor() {
		UUID author = UUID.randomUUID();
		authors.add(author);
		return author;
	}

	private Reply call(String method, String path, String token, String body) throws IOException, InterruptedException {
		HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
				.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
		if (body != null) {
			request.header("Content-Type", "application/json");
		}
		if (token != null) {
			request.header("Authorization", "Bearer " + token);
		}
		HttpResponse<String> response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
		return new Reply(response.statusCode(), response.body().isBlank() ? null : json.readTree(response.body()));
	}

	private Reply createDraft(String token, String type) throws IOException, InterruptedException {
		// Başlık benzersizdir: mükerrer paylaşım kuralı (CONT-18) testleri birbirine karıştırmasın.
		return call("POST", CONTENTS, token, """
				{"type":"%s","title":"Karar testi %s","summary":"Ozet",
				 "body":"Yayin kurallarini karsilayacak kadar uzun bir govde metni."}"""
				.formatted(type, UUID.randomUUID()));
	}

	private String publishedNews(String authorToken) throws IOException, InterruptedException {
		Reply draft = createDraft(authorToken, "NEWS");
		assertThat(draft.status()).isEqualTo(201);
		String id = draft.body().get("id").asString();
		assertThat(call("POST", CONTENTS + "/" + id + "/publish", authorToken, null).status()).isEqualTo(200);
		return id;
	}

	private static JsonNode itemWithId(Reply feed, String id) {
		assertThat(feed.status()).isEqualTo(200);
		return StreamSupport.stream(feed.body().get("items").spliterator(), false)
				.filter(item -> id.equals(item.get("id").asString()))
				.findFirst()
				.orElse(null);
	}

	/**
	 * Yazar adı User Service'tedir. Misafirin liste ve detayda aldığı tek yazar bilgisi {@code authorId}'dir; alan kümesi
	 * birebir sabitlenir, böylece e-posta ya da başka bir kişi bilgisi fark edilmeden eklenemez.
	 */
	@Test
	void guestsReceiveTheAuthorIdInListAndDetailAndNoOtherPersonalData() throws IOException, InterruptedException {
		UUID author = newAuthor();
		String id = publishedNews(AuthTestSupport.userToken(author, "PLAYER"));

		JsonNode card = itemWithId(call("GET", CONTENTS + "?type=NEWS&limit=50", null, null), id);
		Reply detail = call("GET", CONTENTS + "/" + id, null, null);

		assertThat(card).isNotNull();
		assertThat(card.get("authorId").asString()).isEqualTo(author.toString());
		assertThat(card.propertyNames()).containsExactlyInAnyOrder("id", "authorId", "type", "locale", "title", "summary",
				"gameId", "categories", "coverImageUrl", "featured", "publishedAt", "eventId", "campaign", "coverImageAlt", "interaction");
		assertThat(detail.status()).isEqualTo(200);
		assertThat(detail.body().get("authorId").asString()).isEqualTo(author.toString());
		assertThat(detail.body().propertyNames()).containsExactlyInAnyOrder("id", "authorId", "type", "status", "locale",
				"title", "summary", "body", "images", "createdAt", "updatedAt", "gameId", "categories", "sources",
				"featured", "publishedAt", "availableLocales", "removedAt", "removalReason", "eventId", "campaign",
				"interaction", "sourcePublicationDate");
		// Akış sayfası User Service toplu kart ucunun 50 kimlik sınırını aşamaz.
		assertThat(call("GET", CONTENTS + "?limit=51", null, null).status()).isEqualTo(400);
	}

	/** Yasaklama içeriği kendiliğinden kaldırmaz; kaldırma yalnız ayrı bir moderasyon kararıdır (CONT-10). */
	@Test
	void aBanEventLeavesPublishedNewsInPlace() throws IOException, InterruptedException {
		UUID author = newAuthor();
		String id = publishedNews(AuthTestSupport.userToken(author, "PLAYER"));
		UUID eventId = UUID.randomUUID();

		Reply event = call("POST", "/internal/events",
				AuthTestSupport.serviceToken("svc:auth-service", "events:ingest"), """
						{"eventId":"%s","eventType":"AccountStatusChanged","eventVersion":1,"occurredAt":"%s",
						 "producer":"auth-service","aggregateId":"%s",
						 "payload":{"accountId":"%s","status":"BANNED"}}"""
						.formatted(eventId, Instant.now(), author, author));

		assertThat(event.status()).isEqualTo(200);
		assertThat(event.body().get("outcome").asString()).isEqualTo("IGNORED");
		assertThat(call("GET", CONTENTS + "/" + id, null, null).status()).isEqualTo(200);
		assertThat(itemWithId(call("GET", CONTENTS + "?type=NEWS&limit=50", null, null), id)).isNotNull();
		assertThat(jdbc.queryForObject("select status from contents where id = ?", String.class, UUID.fromString(id)))
				.isEqualTo("PUBLISHED");
		assertThat(jdbc.queryForObject("select count(*) from content_moderation_actions where content_id = ?",
				Integer.class, UUID.fromString(id))).isZero();
	}

	/** Etkinlik duyurusu bu aşamada yöneticinin elle açtığı {@code ANNOUNCEMENT} + {@code EVENT} kategorisidir. */
	@Test
	void anEventAnnouncementIsCreatedByHandByAnAdministratorOnly() throws IOException, InterruptedException {
		UUID admin = newAuthor();
		UUID player = newAuthor();
		UUID moderator = newAuthor();
		String adminToken = AuthTestSupport.userToken(admin, "ADMIN");

		assertThat(createDraft(AuthTestSupport.userToken(player, "PLAYER"), "ANNOUNCEMENT").status()).isEqualTo(403);
		assertThat(createDraft(AuthTestSupport.userToken(moderator, "MODERATOR"), "ANNOUNCEMENT").status()).isEqualTo(403);
		Reply draft = createDraft(adminToken, "ANNOUNCEMENT");
		assertThat(draft.status()).isEqualTo(201);
		String id = draft.body().get("id").asString();
		assertThat(call("PUT", CONTENTS + "/" + id + "/categories", adminToken, "{\"categories\":[\"EVENT\"]}").status())
				.isEqualTo(200);
		assertThat(call("POST", CONTENTS + "/" + id + "/publish", adminToken, null).status()).isEqualTo(200);

		JsonNode card = itemWithId(call("GET", CONTENTS + "?type=ANNOUNCEMENT&category=EVENT&limit=50", null, null), id);

		assertThat(card).isNotNull();
		assertThat(card.get("authorId").asString()).isEqualTo(admin.toString());
		assertThat(card.get("categories").get(0).asString()).isEqualTo("EVENT");
	}
}
