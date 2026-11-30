package com.ltz.content;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.JsonNode;

/**
 * Kampanya içeriği (karar 6, FR-CONT-02) ve resmî duyurunun etkinlik bağlantısı (karar 5, EVT-22 content ayağı). Etkinlik
 * doğrulaması, event-service'in detay yanıtını taklit eden <b>sahte</b> bir HTTP sunucusuna karşı sınanır; gerçek
 * event-service doğrulaması ayrı canlı denemededir.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ContentCampaignAndEventLinkHttpIntegrationTest extends ContentApiTestSupport {

	private record Stub(int status, String body, String location) {

		Stub withUnknownStatus() {
			return new Stub(status, body.replace("PLANNED", "POSTPONED"), location);
		}
	}

	private static final Map<String, Stub> EVENTS = new ConcurrentHashMap<>();
	private static final List<String> EVENT_CALLS = new CopyOnWriteArrayList<>();
	private static final HttpServer EVENT_SERVER = startEventServer();

	@DynamicPropertySource
	static void eventService(DynamicPropertyRegistry registry) {
		registry.add("ltz.clients.event-service.url", () -> "http://127.0.0.1:" + EVENT_SERVER.getAddress().getPort());
	}

	@AfterAll
	static void stopEventServer() {
		EVENT_SERVER.stop(0);
	}

	private static HttpServer startEventServer() {
		try {
			HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
			server.createContext("/", exchange -> {
				String path = exchange.getRequestURI().getPath();
				EVENT_CALLS.add(path + " " + exchange.getRequestHeaders().getFirst("Authorization"));
				Stub stub = EVENTS.getOrDefault(path, new Stub(404, "{}", null));
				if (stub.location() != null) {
					exchange.getResponseHeaders().add("Location", stub.location());
				}
				byte[] body = stub.body().getBytes(StandardCharsets.UTF_8);
				exchange.getResponseHeaders().add("Content-Type", "application/json");
				exchange.sendResponseHeaders(stub.status(), body.length);
				try (OutputStream out = exchange.getResponseBody()) {
					out.write(body);
				}
			});
			server.start();
			return server;
		} catch (IOException exception) {
			throw new IllegalStateException(exception);
		}
	}

	/** event-service detay yanıtının biçimi; content'in okumadığı alanlar da bulunur. */
	private static UUID stubEvent(String status, Instant endsAt) {
		UUID id = UUID.randomUUID();
		EVENTS.put(path(id), new Stub(200, """
				{"id":"%s","organizerId":null,"type":"TOURNAMENT","title":"Etkinlik","status":"%s",
				 "startsAt":"2026-01-01T10:00:00Z","endsAt":"%s","capacity":null,"joinable":false}"""
				.formatted(id, status, endsAt), null));
		return id;
	}

	private static String path(UUID eventId) {
		return "/api/v1/event/events/" + eventId;
	}

	private static Instant inDays(int days) {
		return Instant.now().plus(days, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
	}

	private Reply link(String contentId, String token, UUID eventId) throws IOException, InterruptedException {
		return call("PUT", CONTENTS + "/" + contentId + "/event", token, "{\"eventId\":\"" + eventId + "\"}");
	}

	private Reply campaign(String contentId, String token, Instant startsAt, Instant endsAt)
			throws IOException, InterruptedException {
		String start = startsAt == null ? "null" : "\"" + startsAt + "\"";
		return call("PUT", CONTENTS + "/" + contentId + "/campaign", token,
				"{\"startsAt\":" + start + ",\"endsAt\":\"" + endsAt + "\"}");
	}

	// ------------------------------------------------------------------ etkinlik bağlantısı

	@Test
	void anAdministratorLinksAnAnnouncementToAnOpenEventUsingTheirOwnToken() throws IOException, InterruptedException {
		UUID admin = newAccount();
		String adminToken = token(admin, "ADMIN");
		String id = published(adminToken, "ANNOUNCEMENT");
		UUID event = stubEvent("PLANNED", inDays(3));
		EVENT_CALLS.clear();

		Reply linked = link(id, adminToken, event);

		assertThat(linked.status()).isEqualTo(200);
		assertThat(linked.text("eventId")).isEqualTo(event.toString());
		List<String> recordedCalls = List.copyOf(EVENT_CALLS);
		assertThat(recordedCalls).containsExactly(path(event) + " Bearer " + adminToken);
		assertThat(ids(call("GET", CONTENTS + "?eventId=" + event, null, null))).containsExactly(id);
		assertThat(call("GET", CONTENTS + "/" + id, null, null).text("eventId")).isEqualTo(event.toString());

		// Etkinlik sonradan iptal edilir: duyuru ve bağlantı olduğu gibi kalır; aynı bağlantıyı yinelemek Event'i sormaz.
		EVENTS.put(path(event), new Stub(200, EVENTS.get(path(event)).body().replace("PLANNED", "CANCELLED"), null));
		EVENT_CALLS.clear();
		assertThat(call("GET", CONTENTS + "/" + id, null, null).status()).isEqualTo(200);
		assertThat(link(id, adminToken, event).status()).isEqualTo(200);
		assertThat(EVENT_CALLS).isEmpty();
		// İptal edilmiş etkinliğe yeni bir duyuru bağlanamaz.
		assertThat(link(published(adminToken, "ANNOUNCEMENT"), adminToken, event).status()).isEqualTo(422);

		Reply unlinked = call("DELETE", CONTENTS + "/" + id + "/event", adminToken, null);
		assertThat(unlinked.status()).isEqualTo(200);
		assertThat(unlinked.body().get("eventId").isNull()).isTrue();
		assertThat(ids(call("GET", CONTENTS + "?eventId=" + event, null, null))).isEmpty();
		assertThat(auditTrail(id)).containsExactly("CREATE:" + admin, "PUBLISH:" + admin, "EVENT_LINK:" + admin,
				"EVENT_UNLINK:" + admin);
	}

	@Test
	void aMissingFinishedOrCancelledEventIsRejectedAndNothingIsStored() throws IOException, InterruptedException {
		String adminToken = token(newAccount(), "ADMIN");
		String id = draft(adminToken, "ANNOUNCEMENT");
		List<UUID> rejected = List.of(UUID.randomUUID(), stubEvent("CANCELLED", inDays(3)),
				stubEvent("COMPLETED", inDays(3)),
				// event-service süresi geçen etkinliğin durumunu değiştirmez: bitiş zamanı ayrıca denetlenir.
				stubEvent("PLANNED", Instant.now().minusSeconds(60)), stubEvent("ACTIVE", Instant.now().minusSeconds(1)));

		for (UUID event : rejected) {
			assertThat(link(id, adminToken, event).status()).isEqualTo(422);
		}
		assertThat(link(id, adminToken, stubEvent("ACTIVE", inDays(1))).status()).isEqualTo(200);
		assertThat(call("DELETE", CONTENTS + "/" + id + "/event", adminToken, null).status()).isEqualTo(200);
		assertThat(call("GET", CONTENTS + "/" + id, adminToken, null).body().get("eventId").isNull()).isTrue();
	}

	@Test
	void anUnverifiableEventIsNeverLinked() throws IOException, InterruptedException {
		String adminToken = token(newAccount(), "ADMIN");
		String id = draft(adminToken, "ANNOUNCEMENT");
		UUID open = stubEvent("PLANNED", inDays(2));
		String openBody = EVENTS.get(path(open)).body();
		List<Stub> broken = List.of(new Stub(500, "{}", null), new Stub(401, "{}", null), new Stub(403, "{}", null),
				new Stub(200, "{}", null), new Stub(200, openBody, null).withUnknownStatus(),
				// Yönlendirme izlenmez: token başka adrese gitmez.
				new Stub(307, "", path(open)));

		for (Stub stub : broken) {
			UUID event = UUID.randomUUID();
			EVENTS.put(path(event), stub);
			EVENT_CALLS.clear();
			assertThat(link(id, adminToken, event).status()).as("stub %s", stub.status()).isEqualTo(503);
			assertThat(EVENT_CALLS).hasSize(1);
		}
		assertThat(jdbc.queryForObject("select event_id from contents where id = ?", UUID.class, UUID.fromString(id)))
				.isNull();
	}

	@Test
	void onlyAnAdministratorLinksAndOnlyAnnouncements() throws IOException, InterruptedException {
		UUID writer = newAccount();
		String writerToken = token(writer, "PLAYER");
		String adminToken = token(newAccount(), "ADMIN");
		String announcement = published(adminToken, "ANNOUNCEMENT");
		UUID event = stubEvent("PLANNED", inDays(2));
		EVENT_CALLS.clear();

		assertThat(link(published(writerToken, "NEWS"), writerToken, event).status()).isEqualTo(403);
		assertThat(link(announcement, writerToken, event).status()).isEqualTo(403);
		assertThat(link(announcement, token(UUID.randomUUID(), "MODERATOR"), event).status()).isEqualTo(403);
		assertThat(link(announcement, null, event).status()).isEqualTo(401);
		assertThat(link(published(adminToken, "NEWS"), adminToken, event).status()).isEqualTo(400);
		assertThat(call("PUT", CONTENTS + "/" + announcement + "/event", adminToken, "{}").status()).isEqualTo(400);
		// Yetkisiz denemeler Event'e hiç ulaşmaz.
		assertThat(EVENT_CALLS).isEmpty();
	}

	// ------------------------------------------------------------------ kampanya

	@Test
	void anAdministratorSchedulesACampaignAndItsStatusFollowsTheDates() throws IOException, InterruptedException {
		UUID admin = newAccount();
		String adminToken = token(admin, "ADMIN");
		String active = published(adminToken, "NEWS");
		String upcoming = published(adminToken, "ANNOUNCEMENT");
		String expired = published(adminToken, "NEWS");

		Reply scheduled = campaign(active, adminToken, null, inDays(5));
		assertThat(scheduled.status()).isEqualTo(200);
		assertThat(scheduled.body().get("campaign").get("status").asString()).isEqualTo("ACTIVE");
		assertThat(scheduled.body().get("categories").get(0).asString()).isEqualTo("CAMPAIGN");
		assertThat(campaign(upcoming, adminToken, inDays(2), inDays(5)).body().get("campaign").get("status").asString())
				.isEqualTo("UPCOMING");
		assertThat(campaign(expired, adminToken, null, inDays(5)).status()).isEqualTo(200);
		jdbc.update("update contents set campaign_ends_at = now() - interval '1 hour' where id = ?",
				UUID.fromString(expired));

		String base = CONTENTS + "?category=CAMPAIGN&limit=50&campaignStatus=";
		assertThat(ids(call("GET", base + "ACTIVE", null, null))).contains(active).doesNotContain(upcoming, expired);
		assertThat(ids(call("GET", base + "UPCOMING", null, null))).contains(upcoming).doesNotContain(active, expired);
		assertThat(ids(call("GET", base + "EXPIRED", null, null))).contains(expired).doesNotContain(active, upcoming);
		// Süresi dolan yayında kalır ve durumuyla gösterilir.
		JsonNode card = items(call("GET", CONTENTS + "?category=CAMPAIGN&limit=50", null, null)).stream()
				.filter(item -> expired.equals(item.get("id").asString())).findFirst().orElseThrow();
		assertThat(card.get("campaign").get("status").asString()).isEqualTo("EXPIRED");
		assertThat(call("GET", base + "LATER", null, null).status()).isEqualTo(400);

		assertThat(campaign(active, adminToken, null, Instant.now().minusSeconds(5)).status()).isEqualTo(400);
		assertThat(campaign(active, adminToken, inDays(6), inDays(5)).status()).isEqualTo(400);
		assertThat(call("PUT", CONTENTS + "/" + active + "/campaign", adminToken, "{}").status()).isEqualTo(400);

		Reply removed = call("DELETE", CONTENTS + "/" + active + "/campaign", adminToken, null);
		assertThat(removed.status()).isEqualTo(200);
		assertThat(removed.body().get("campaign").isNull()).isTrue();
		assertThat(removed.body().get("categories").size()).isZero();
		assertThat(auditTrail(active)).containsExactly("CAMPAIGN_SET:" + admin, "CAMPAIGN_REMOVE:" + admin);
	}

	@Test
	void theCampaignRuleAppliesToCampaignContentOnly() throws IOException, InterruptedException {
		UUID writer = newAccount();
		String writerToken = token(writer, "PLAYER");
		String news = published(writerToken, "NEWS");

		// Kullanıcının kampanya yapma hakkı yoktur; sıradan haberini oluşturma, düzenleme ve yayımlama hakkı aynen sürer.
		assertThat(campaign(news, writerToken, null, inDays(3)).status()).isEqualTo(403);
		assertThat(call("PUT", CONTENTS + "/" + news + "/categories", writerToken, "{\"categories\":[\"CAMPAIGN\"]}").status())
				.isEqualTo(400);
		assertThat(call("PUT", CONTENTS + "/" + news + "/categories", writerToken, "{\"categories\":[\"PC\"]}").status())
				.isEqualTo(200);
		assertThat(call("PATCH", CONTENTS + "/" + news, writerToken, "{\"title\":\"Siradan haber duzenlendi\"}").status())
				.isEqualTo(200);

		// Yönetici başkasının haberini kampanya yapamaz (karar 2).
		String adminToken = token(newAccount(), "ADMIN");
		assertThat(campaign(news, adminToken, null, inDays(3)).status()).isEqualTo(403);

		// Yöneticiyken kampanya açan, rolü alınınca değiştiremez ve yayımlayamaz; kendi içeriğini silebilir.
		UUID former = newAccount();
		String draftId = draft(token(former, "ADMIN"), "NEWS");
		assertThat(campaign(draftId, token(former, "ADMIN"), null, inDays(3)).status()).isEqualTo(200);
		String demoted = token(former, "PLAYER");
		assertThat(call("PATCH", CONTENTS + "/" + draftId, demoted, "{\"title\":\"Sahte kampanya denemesi\"}").status())
				.isEqualTo(403);
		assertThat(call("POST", CONTENTS + "/" + draftId + "/publish", demoted, null).status()).isEqualTo(403);
		assertThat(upload(draftId, demoted, TestImages.png(8, 8), null, null).status()).isEqualTo(403);
		assertThat(call("DELETE", CONTENTS + "/" + draftId, demoted, null).status()).isEqualTo(204);
	}

	@Test
	void theCampaignCategoryCountsTowardsTheLimitAndSurvivesCategoryReplacement()
			throws IOException, InterruptedException {
		String adminToken = token(newAccount(), "ADMIN");
		String id = draft(adminToken, "NEWS");
		String categories = CONTENTS + "/" + id + "/categories";
		assertThat(call("PUT", categories, adminToken,
				"{\"categories\":[\"PC\",\"XBOX\",\"VR\",\"MOBILE\",\"GUIDE\"]}").status()).isEqualTo(200);
		assertThat(campaign(id, adminToken, null, inDays(1)).status()).isEqualTo(400);
		assertThat(call("PUT", categories, adminToken, "{\"categories\":[\"PC\"]}").status()).isEqualTo(200);
		assertThat(campaign(id, adminToken, null, inDays(1)).status()).isEqualTo(200);

		Reply replaced = call("PUT", categories, adminToken, "{\"categories\":[\"XBOX\"]}");

		assertThat(replaced.status()).isEqualTo(200);
		assertThat(replaced.body().get("categories").valueStream().map(JsonNode::asString))
				.containsExactly("XBOX", "CAMPAIGN");
		assertThat(call("PUT", categories, adminToken, "{\"categories\":[\"CAMPAIGN\",\"PC\"]}").status()).isEqualTo(200);
		assertThat(call("PUT", categories, adminToken,
				"{\"categories\":[\"PC\",\"XBOX\",\"VR\",\"MOBILE\",\"GUIDE\"]}").status()).isEqualTo(400);
	}
}
