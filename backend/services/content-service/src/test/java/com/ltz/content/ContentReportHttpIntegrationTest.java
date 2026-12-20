package com.ltz.content;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import tools.jackson.databind.JsonNode;

/**
 * Haber ve haber yorumu raporlama (2026-12-20, V200 eki) ile moderatör hedef önizlemesi. Gerçek HTTP portu, güvenlik zinciri
 * ve PostgreSQL üzerinde: kimlik doğrulama, sahiplik (kendi içeriğini raporlayamama), tekillik, saatlik sınır, girdi doğrulama,
 * rapor ile {@code ContentReported} olayının aynı transaction'da yazılması ve önizlemenin yalnız MODERATOR/ADMIN'e açık olması.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ContentReportHttpIntegrationTest extends ContentApiTestSupport {

	private static final String TARGETS = "/api/v1/content/moderation/targets";

	private static String reports(String contentId) {
		return CONTENTS + "/" + contentId + "/reports";
	}

	private static String comments(String contentId) {
		return CONTENTS + "/" + contentId + "/comments";
	}

	private static String commentReports(String contentId, String commentId) {
		return comments(contentId) + "/" + commentId + "/reports";
	}

	private static String report(String reason, String detail) {
		return detail == null ? "{\"reason\":\"%s\"}".formatted(reason) : "{\"reason\":\"%s\",\"detail\":\"%s\"}".formatted(reason, detail);
	}

	private Map<String, Object> storedReport(String reportId) {
		return jdbc.queryForMap("select target_type, target_id, content_id, reporter_id, target_author_id, reason, detail, status"
				+ " from content_reports where id = ?", UUID.fromString(reportId));
	}

	private List<Map<String, Object>> reportedEvents(String reportId) {
		return jdbc.queryForList("select aggregate_type, cast(payload as text) as payload from outbox_events"
				+ " where event_type = 'ContentReported' and aggregate_id = ?", UUID.fromString(reportId));
	}

	@Test
	void aPublishedNewsIsReportedOnceByAnotherUserTogetherWithItsOutboxEvent() throws IOException, InterruptedException {
		UUID owner = newAccount();
		UUID reporter = newAccount();
		String ownerToken = token(owner);
		String reporterToken = token(reporter);
		String id = published(ownerToken, "NEWS");

		assertThat(call("POST", reports(id), null, report("SPAM", null)).status()).isEqualTo(401);
		// Kişi kendi haberini raporlayamaz.
		assertThat(call("POST", reports(id), ownerToken, report("SPAM", null)).status()).isEqualTo(422);

		Reply created = call("POST", reports(id), reporterToken, report("MISINFORMATION", "  Kaynak uydurma  "));
		assertThat(created.status()).isEqualTo(201);
		assertThat(created.text("targetType")).isEqualTo("NEWS");
		assertThat(created.text("targetId")).isEqualTo(id);
		assertThat(created.text("contentId")).isEqualTo(id);
		assertThat(created.text("reason")).isEqualTo("MISINFORMATION");
		assertThat(created.text("status")).isEqualTo("OPEN");
		// Yanıt hedefin yazarını ve raporlayanı açıklamaz.
		assertThat(created.body().propertyNames()).containsExactlyInAnyOrder("id", "targetType", "targetId", "contentId", "reason",
				"status", "createdAt");

		String reportId = created.text("id");
		Map<String, Object> row = storedReport(reportId);
		assertThat(row.get("reporter_id")).isEqualTo(reporter);
		assertThat(row.get("target_author_id")).isEqualTo(owner);
		assertThat(row.get("detail")).isEqualTo("Kaynak uydurma");
		assertThat(row.get("status")).isEqualTo("OPEN");

		List<Map<String, Object>> events = reportedEvents(reportId);
		assertThat(events).hasSize(1);
		assertThat(events.getFirst().get("aggregate_type")).isEqualTo("REPORT");
		JsonNode payload = json.readTree((String) events.getFirst().get("payload"));
		assertThat(payload.get("targetType").asString()).isEqualTo("NEWS");
		assertThat(payload.get("targetId").asString()).isEqualTo(id);
		assertThat(payload.get("targetAuthorId").asString()).isEqualTo(owner.toString());
		assertThat(payload.get("reporterId").asString()).isEqualTo(reporter.toString());
		assertThat(payload.get("detail").asString()).isEqualTo("Kaynak uydurma");

		// Aynı hedef ikinci kez raporlanamaz; yeni satır ya da olay oluşmaz.
		assertThat(call("POST", reports(id), reporterToken, report("SPAM", null)).status()).isEqualTo(409);
		assertThat(jdbc.queryForObject("select count(*) from content_reports where reporter_id = ?", Long.class, reporter)).isOne();
	}

	@Test
	void draftsMissingContentAndInvalidRequestsAreNotReported() throws IOException, InterruptedException {
		String ownerToken = token(newAccount());
		String reporterToken = token(newAccount());
		String draft = draft(ownerToken, "NEWS");
		String id = published(ownerToken, "NEWS");

		// Başkasının taslağı yokmuş gibi davranır (varlığı sızdırılmaz); kendi taslağı etkileşime kapalıdır.
		assertThat(call("POST", reports(draft), reporterToken, report("SPAM", null)).status()).isEqualTo(404);
		assertThat(call("POST", reports(draft), ownerToken, report("SPAM", null)).status()).isEqualTo(409);
		assertThat(call("POST", reports(UUID.randomUUID().toString()), reporterToken, report("SPAM", null)).status()).isEqualTo(404);

		for (String invalid : List.of("{}", report("BORING", null), report("SPAM", "a".repeat(501)),
				"{\"reason\":\"SPAM\",\"detail\":\"satir\\u0007\"}", "{\"reason\":\"SPAM\",\"extra\":1}")) {
			assertThat(call("POST", reports(id), reporterToken, invalid).status()).as(invalid).isEqualTo(400);
		}
		// Boş açıklama saklanmaz (null).
		Reply blank = call("POST", reports(id), reporterToken, report("OTHER", "   "));
		assertThat(blank.status()).isEqualTo(201);
		assertThat(storedReport(blank.text("id")).get("detail")).isNull();
	}

	@Test
	void aVisibleCommentOfAnotherUserIsReportedOnlyOnceAndOnlyUnderItsOwnNews() throws IOException, InterruptedException {
		UUID commenter = newAccount();
		String ownerToken = token(newAccount());
		String commenterToken = token(commenter);
		String reporterToken = token(newAccount());
		String id = published(ownerToken, "NEWS");
		String otherNews = published(ownerToken, "NEWS");
		String commentId = call("POST", comments(id), commenterToken, "{\"body\":\"Bu haber yanlis\"}").text("id");

		assertThat(call("POST", commentReports(id, commentId), commenterToken, report("SPAM", null)).status()).isEqualTo(422);
		// Yorum başka haberin altında aranırsa bulunmaz.
		assertThat(call("POST", commentReports(otherNews, commentId), reporterToken, report("SPAM", null)).status()).isEqualTo(404);
		assertThat(call("POST", commentReports(id, UUID.randomUUID().toString()), reporterToken, report("SPAM", null)).status())
				.isEqualTo(404);

		Reply created = call("POST", commentReports(id, commentId), reporterToken, report("HARASSMENT", null));
		assertThat(created.status()).isEqualTo(201);
		assertThat(created.text("targetType")).isEqualTo("NEWS_COMMENT");
		assertThat(created.text("targetId")).isEqualTo(commentId);
		assertThat(created.text("contentId")).isEqualTo(id);
		assertThat(storedReport(created.text("id")).get("target_author_id")).isEqualTo(commenter);
		assertThat(reportedEvents(created.text("id"))).hasSize(1);
		assertThat(call("POST", commentReports(id, commentId), reporterToken, report("SPAM", null)).status()).isEqualTo(409);

		// Yazarı sildiği yorum artık raporlanamaz.
		String deleted = call("POST", comments(id), commenterToken, "{\"body\":\"Silinecek yorum\"}").text("id");
		assertThat(call("DELETE", comments(id) + "/" + deleted, commenterToken, null).status()).isEqualTo(204);
		assertThat(call("POST", commentReports(id, deleted), reporterToken, report("SPAM", null)).status()).isEqualTo(404);
	}

	@Test
	void aReporterIsLimitedToTwentyReportsPerHour() throws IOException, InterruptedException {
		UUID owner = newAccount();
		UUID reporter = newAccount();
		String id = published(token(owner), "NEWS");
		for (int index = 0; index < 20; index++) {
			jdbc.update("insert into content_reports (id, target_type, target_id, content_id, reporter_id, target_author_id, reason,"
					+ " status, created_at, updated_at) values (?, 'NEWS_COMMENT', ?, ?, ?, ?, 'SPAM', 'OPEN',"
					+ " now() - interval '1 minute', now() - interval '1 minute')",
					UUID.randomUUID(), UUID.randomUUID(), UUID.fromString(id), reporter, owner);
		}

		Reply limited = call("POST", reports(id), token(reporter), report("SPAM", null));
		assertThat(limited.status()).isEqualTo(429);
		assertThat(limited.raw().headers().firstValue("Retry-After")).contains("3600");
		assertThat(jdbc.queryForObject("select count(*) from content_reports where reporter_id = ? and target_type = 'NEWS'",
				Long.class, reporter)).isZero();
	}

	@Test
	void onlyModeratorsAndAdministratorsPreviewAReportedNewsOrComment() throws IOException, InterruptedException {
		UUID owner = newAccount();
		UUID commenter = newAccount();
		String id = published(token(owner), "NEWS");
		String commentId = call("POST", comments(id), token(commenter), "{\"body\":\"Raporlanan yorum\"}").text("id");
		String news = TARGETS + "/NEWS/" + id;

		assertThat(call("GET", news, null, null).status()).isEqualTo(401);
		assertThat(call("GET", news, token(UUID.randomUUID(), "PLAYER"), null).status()).isEqualTo(403);

		Reply byModerator = call("GET", news, token(UUID.randomUUID(), "MODERATOR"), null);
		assertThat(byModerator.status()).isEqualTo(200);
		assertThat(byModerator.text("contentId")).isEqualTo(id);
		assertThat(byModerator.text("contentType")).isEqualTo("NEWS");
		assertThat(byModerator.text("title")).startsWith("Test ");
		assertThat(byModerator.text("body")).contains("Yayin kurallarini");
		assertThat(byModerator.text("status")).isEqualTo("PUBLISHED");
		assertThat(byModerator.text("authorId")).isEqualTo(owner.toString());

		Reply comment = call("GET", TARGETS + "/NEWS_COMMENT/" + commentId, token(UUID.randomUUID(), "ADMIN"), null);
		assertThat(comment.status()).isEqualTo(200);
		assertThat(comment.text("contentId")).isEqualTo(id);
		assertThat(comment.text("body")).isEqualTo("Raporlanan yorum");
		assertThat(comment.text("status")).isEqualTo("VISIBLE");
		assertThat(comment.text("authorId")).isEqualTo(commenter.toString());

		String moderator = token(UUID.randomUUID(), "MODERATOR");
		assertThat(call("GET", TARGETS + "/NEWS/" + UUID.randomUUID(), moderator, null).status()).isEqualTo(404);
		assertThat(call("GET", TARGETS + "/NEWS_COMMENT/" + UUID.randomUUID(), moderator, null).status()).isEqualTo(404);
		assertThat(call("GET", TARGETS + "/PROFILE/" + id, moderator, null).status()).isEqualTo(400);
	}
}
