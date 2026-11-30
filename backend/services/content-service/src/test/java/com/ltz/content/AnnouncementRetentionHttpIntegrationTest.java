package com.ltz.content;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import tools.jackson.databind.JsonNode;

/**
 * Karar 3'ün <b>devrede olmayan</b> davranışı: saklama ayarı yalnız bu testte açılır. Üretim varsayılanı kapalıdır ve
 * Auth sahibinin teyidi gelmeden açılmaz (docs/service-docs/docs-content/auth-service/talep/req-03.md). Test, teyit
 * geldiğinde açılacak davranışın hazır olduğunu doğrular.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = "ltz.content.erasure.retain-official-announcements=true")
class AnnouncementRetentionHttpIntegrationTest extends ContentApiTestSupport {

	private static final UUID NIL = new UUID(0L, 0L);
	private static final String SAME_TEXT = """
			{"type":"ANNOUNCEMENT","title":"Ayni metinli resmi duyuru","summary":"Ozet",
			 "body":"Yayin kurallarini karsilayacak kadar uzun bir govde metni."}""";

	@AfterEach
	void removeAnonymisedAnnouncements() {
		jdbc.update("delete from contents where author_id = ?", NIL);
	}

	private String publishedWithSameText(String token) throws IOException, InterruptedException {
		Reply created = call("POST", CONTENTS, token, SAME_TEXT);
		assertThat(created.status()).isEqualTo(201);
		String id = created.text("id");
		assertThat(call("POST", CONTENTS + "/" + id + "/publish", token, null).status()).isEqualTo(200);
		return id;
	}

	private int rows(String contentId) {
		return jdbc.queryForObject("select count(*) from contents where id = ?", Integer.class,
				UUID.fromString(contentId));
	}

	@Test
	void publishedAndRemovedAnnouncementsSurviveAnonymouslyWhileEverythingElseIsErased()
			throws IOException, InterruptedException {
		UUID first = newAccount();
		UUID second = newAccount();
		String firstToken = token(first, "ADMIN");
		String live = publishedWithSameText(firstToken);
		String twin = publishedWithSameText(token(second, "ADMIN"));
		String removed = published(firstToken, "ANNOUNCEMENT");
		jdbc.update("update contents set status = 'REMOVED', removed_at = now(), removed_by = ?, removed_reason = ? "
				+ "where id = ?", second, "Guncel degil", UUID.fromString(removed));
		String draftAnnouncement = draft(firstToken, "ANNOUNCEMENT");
		String news = published(firstToken, "NEWS");
		String deleted = published(firstToken, "ANNOUNCEMENT");
		assertThat(call("DELETE", CONTENTS + "/" + deleted, firstToken, null).status()).isEqualTo(204);

		assertThat(erase(first)).isEqualTo(204);
		// Aynı metinli ikinci duyurunun anonimleşmesi tekil indekse takılmaz.
		assertThat(erase(second)).isEqualTo(204);
		assertThat(erase(second)).isEqualTo(204);

		for (String id : new String[] { live, twin }) {
			Reply detail = call("GET", CONTENTS + "/" + id, null, null);
			assertThat(detail.status()).isEqualTo(200);
			assertThat(detail.text("authorId")).isEqualTo(NIL.toString());
		}
		assertThat(rows(draftAnnouncement)).isZero();
		assertThat(rows(news)).isZero();
		assertThat(rows(deleted)).isZero();
		assertThat(jdbc.queryForList("select author_id || '|' || removed_by || '|' || status from contents where id = ?",
				String.class, UUID.fromString(removed))).containsExactly(NIL + "|" + NIL + "|REMOVED");
		assertThat(jdbc.queryForObject("select count(*) from audit_logs where actor_id in (?, ?)", Integer.class, first,
				second)).isZero();

		// Saklanan duyuru sahipsiz kalmaz: her yönetici yönetebilir.
		String successor = token(newAccount(), "ADMIN");
		assertThat(call("PATCH", CONTENTS + "/" + live, successor, "{\"title\":\"Devralinan resmi duyuru\"}").status())
				.isEqualTo(200);
		JsonNode listed = items(call("GET", MINE + "?scope=OFFICIAL&limit=50", successor, null)).stream()
				.filter(item -> removed.equals(item.get("id").asString())).findFirst().orElseThrow();
		assertThat(listed.get("authorId").asString()).isEqualTo(NIL.toString());
		assertThat(call("DELETE", CONTENTS + "/" + twin, successor, null).status()).isEqualTo(204);
	}
}
