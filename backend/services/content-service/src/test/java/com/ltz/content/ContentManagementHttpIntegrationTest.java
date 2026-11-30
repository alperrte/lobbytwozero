package com.ltz.content;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;

import tools.jackson.databind.JsonNode;

/**
 * Resmî duyuruyu her yöneticinin yönetmesi (karar 1), başkasının haberinde yöneticiye ek hak verilmemesi (karar 2),
 * yönetici denetim kaydı (NFR-SEC-06) ve "kendi içeriklerim" listesi (karar 4, CONT-08).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ContentManagementHttpIntegrationTest extends ContentApiTestSupport {

	@Test
	void anyAdministratorManagesAnotherAdministratorsAnnouncementAndEveryChangeIsAudited()
			throws IOException, InterruptedException {
		UUID author = newAccount();
		UUID colleague = newAccount();
		String authorToken = token(author, "ADMIN");
		String colleagueToken = token(colleague, "ADMIN");
		String id = draft(authorToken, "ANNOUNCEMENT");
		String url = CONTENTS + "/" + id;

		// Başka yönetici taslağı görür; oyuncu, moderatör ve misafir için taslak yoktur.
		assertThat(call("GET", url, colleagueToken, null).status()).isEqualTo(200);
		assertThat(call("GET", url, token(UUID.randomUUID(), "PLAYER"), null).status()).isEqualTo(404);
		assertThat(call("GET", url, token(UUID.randomUUID(), "MODERATOR"), null).status()).isEqualTo(404);
		assertThat(call("GET", url, null, null).status()).isEqualTo(404);

		assertThat(call("PATCH", url, colleagueToken, "{\"title\":\"Duzeltilmis duyuru basligi\"}").status()).isEqualTo(200);
		assertThat(call("PUT", url + "/translations/en", colleagueToken,
				"{\"title\":\"English\",\"body\":\"This English body is clearly longer than thirty characters.\"}").status())
				.isEqualTo(200);
		assertThat(call("PUT", url + "/categories", colleagueToken, "{\"categories\":[\"UPDATE\"]}").status()).isEqualTo(200);
		assertThat(call("PUT", url + "/sources", colleagueToken,
				"{\"sources\":[{\"title\":\"LTZ\",\"url\":\"https://example.com/a\"}]}").status()).isEqualTo(200);
		Reply image = upload(id, colleagueToken, TestImages.png(20, 10), "Duyuru gorseli", null);
		assertThat(image.status()).isEqualTo(201);
		assertThat(call("GET", image.text("contentUrl"), colleagueToken, null).status()).isEqualTo(200);
		assertThat(call("DELETE", url + "/images/" + image.text("id"), colleagueToken, null).status()).isEqualTo(204);
		assertThat(call("DELETE", url + "/translations/en", colleagueToken, null).status()).isEqualTo(200);
		Reply published = call("POST", url + "/publish", colleagueToken, null);
		assertThat(published.status()).isEqualTo(200);
		// Yazar değişmez: yöneten kişi yazar olmaz.
		assertThat(published.text("authorId")).isEqualTo(author.toString());

		// Yayımlanmış duyuruyu yönetici olmayan değiştiremez; rolü alınmış yazar da.
		String edit = "{\"title\":\"Yetkisiz duzenleme denemesi\"}";
		assertThat(call("PATCH", url, token(UUID.randomUUID(), "PLAYER"), edit).status()).isEqualTo(403);
		assertThat(call("PATCH", url, token(author, "PLAYER"), edit).status()).isEqualTo(403);
		assertThat(call("DELETE", url, token(author, "PLAYER"), null).status()).isEqualTo(403);

		assertThat(call("PATCH", url, colleagueToken, "{\"title\":\"Yayindaki duyuru guncellendi\"}").status()).isEqualTo(200);
		assertThat(call("GET", url, null, null).text("title")).isEqualTo("Yayindaki duyuru guncellendi");
		assertThat(call("DELETE", url, colleagueToken, null).status()).isEqualTo(204);
		assertThat(call("GET", url, authorToken, null).status()).isEqualTo(404);

		assertThat(auditTrail(id)).containsExactly("CREATE:" + author, "UPDATE:" + colleague,
				"TRANSLATION_PUT:" + colleague, "CATEGORIES_REPLACE:" + colleague, "SOURCES_REPLACE:" + colleague,
				"IMAGE_ADD:" + colleague, "IMAGE_DELETE:" + colleague, "TRANSLATION_DELETE:" + colleague,
				"PUBLISH:" + colleague, "UPDATE:" + colleague, "DELETE:" + colleague);
	}

	@Test
	void theAdministratorRoleGivesNoRightsOverAnotherUsersNews() throws IOException, InterruptedException {
		UUID writer = newAccount();
		String writerToken = token(writer, "PLAYER");
		UUID admin = newAccount();
		String adminToken = token(admin, "ADMIN");
		String draftId = draft(writerToken, "NEWS");
		String liveId = published(writerToken, "NEWS");

		assertThat(call("GET", CONTENTS + "/" + draftId, adminToken, null).status()).isEqualTo(404);
		assertThat(call("POST", CONTENTS + "/" + draftId + "/publish", adminToken, null).status()).isEqualTo(404);
		assertThat(call("PATCH", CONTENTS + "/" + liveId, adminToken, "{\"title\":\"Yonetici degistiremez\"}").status())
				.isEqualTo(403);
		assertThat(call("DELETE", CONTENTS + "/" + liveId, adminToken, null).status()).isEqualTo(403);
		assertThat(upload(liveId, adminToken, TestImages.png(8, 8), null, null).status()).isEqualTo(403);
		assertThat(call("PUT", CONTENTS + "/" + liveId + "/categories", adminToken, "{\"categories\":[]}").status())
				.isEqualTo(403);

		// Öne çıkarma yöneticinin mevcut yetkisidir ve her içerikte kayda yazılır; kullanıcının kendi işlemleri yazılmaz.
		assertThat(call("PUT", CONTENTS + "/" + liveId + "/featured", adminToken, null).status()).isEqualTo(200);
		assertThat(call("PUT", CONTENTS + "/" + liveId + "/featured", adminToken, null).status()).isEqualTo(200);
		assertThat(call("DELETE", CONTENTS + "/" + liveId + "/featured", adminToken, null).status()).isEqualTo(200);
		assertThat(auditTrail(liveId)).containsExactly("FEATURE:" + admin, "UNFEATURE:" + admin);

		// Yöneticinin kendi sıradan haberi de kayda yazılmaz.
		assertThat(auditTrail(published(adminToken, "NEWS"))).isEmpty();
	}

	@Test
	void theAuditTrailCannotBeRewrittenInTheDatabase() throws IOException, InterruptedException {
		UUID admin = newAccount();
		String id = draft(token(admin, "ADMIN"), "ANNOUNCEMENT");
		UUID target = UUID.fromString(id);

		assertThatThrownBy(() -> jdbc.update("delete from audit_logs where target_id = ?", target))
				.isInstanceOf(DataAccessException.class).hasMessageContaining("append-only");
		assertThatThrownBy(() -> jdbc.update("update audit_logs set action = 'DELETE' where target_id = ?", target))
				.isInstanceOf(DataAccessException.class).hasMessageContaining("append-only");
		UUID forgedActor = UUID.randomUUID();
		assertThatThrownBy(() -> jdbc.update("update audit_logs set actor_id = ? where target_id = ?", forgedActor,
				target)).isInstanceOf(DataAccessException.class).hasMessageContaining("append-only");
		// Anonimleştirme bahanesiyle başka alan da değiştirilemez.
		UUID anonymousActor = new UUID(0L, 0L);
		assertThatThrownBy(() -> jdbc.update(
				"update audit_logs set actor_id = ?, action = 'DELETE' where target_id = ?", anonymousActor, target))
				.isInstanceOf(DataAccessException.class).hasMessageContaining("append-only");
		assertThatThrownBy(() -> jdbc.execute("truncate audit_logs"))
				.isInstanceOf(DataAccessException.class).hasMessageContaining("append-only");
		assertThat(auditTrail(id)).containsExactly("CREATE:" + admin);
	}

	/** Saklama ayarı kapalıdır (varsayılan): onaylı silme politikası değişmeden uygulanır. */
	@Test
	void withTheDefaultSettingErasingAnAdministratorStillDeletesTheirAnnouncements()
			throws IOException, InterruptedException {
		UUID leaving = newAccount();
		String announcement = published(token(leaving, "ADMIN"), "ANNOUNCEMENT");
		UUID colleague = newAccount();
		String kept = published(token(colleague, "ADMIN"), "ANNOUNCEMENT");
		assertThat(call("PATCH", CONTENTS + "/" + kept, token(leaving, "ADMIN"),
				"{\"title\":\"Ayrilan yoneticinin duzenledigi duyuru\"}").status()).isEqualTo(200);

		assertThat(erase(leaving)).isEqualTo(204);

		assertThat(call("GET", CONTENTS + "/" + announcement, null, null).status()).isEqualTo(404);
		assertThat(jdbc.queryForObject("select count(*) from contents where id = ?", Integer.class,
				UUID.fromString(announcement))).isZero();
		assertThat(call("GET", CONTENTS + "/" + kept, null, null).status()).isEqualTo(200);
		// Denetim kayıtları kalır; silinen hesabın aktör kimliği anonimleşir, diğeri değişmez.
		UUID nil = new UUID(0L, 0L);
		assertThat(auditTrail(announcement)).containsExactly("CREATE:" + nil, "PUBLISH:" + nil);
		assertThat(auditTrail(kept)).containsExactly("CREATE:" + colleague, "PUBLISH:" + colleague, "UPDATE:" + nil);
		assertThat(jdbc.queryForObject("select count(*) from audit_logs where actor_id = ?", Integer.class, leaving))
				.isZero();
	}

	@Test
	void theOwnListShowsDraftsPublishedAndRemovedContentOnlyToTheirOwner() throws IOException, InterruptedException {
		UUID writer = newAccount();
		String writerToken = token(writer, "PLAYER");
		String draftId = draft(writerToken, "NEWS");
		String liveId = published(writerToken, "NEWS");
		String removedId = published(writerToken, "USER_CONTENT");
		String deletedId = draft(writerToken, "NEWS");
		assertThat(call("DELETE", CONTENTS + "/" + deletedId, writerToken, null).status()).isEqualTo(204);
		jdbc.update("update contents set status = 'REMOVED', removed_at = now(), removed_by = ?, removed_reason = ? "
				+ "where id = ?", UUID.randomUUID(), "Kural disi", UUID.fromString(removedId));
		draft(token(newAccount(), "PLAYER"), "NEWS");

		Reply all = call("GET", MINE, writerToken, null);

		assertThat(ids(all)).containsExactly(removedId, liveId, draftId);
		assertThat(all.raw().headers().firstValue("Cache-Control").orElse("")).contains("no-store").contains("private");
		JsonNode removed = items(all).getFirst();
		assertThat(removed.get("status").asString()).isEqualTo("REMOVED");
		assertThat(removed.get("removalReason").asString()).isEqualTo("Kural disi");
		assertThat(removed.propertyNames()).doesNotContain("removedBy", "email", "body");
		assertThat(ids(call("GET", MINE + "?status=DRAFT", writerToken, null))).containsExactly(draftId);
		assertThat(ids(call("GET", MINE + "?type=NEWS", writerToken, null))).containsExactly(liveId, draftId);

		Reply first = call("GET", MINE + "?limit=2", writerToken, null);
		assertThat(ids(first)).containsExactly(removedId, liveId);
		Reply second = call("GET", MINE + "?limit=2&cursor=" + first.text("nextCursor"), writerToken, null);
		assertThat(ids(second)).containsExactly(draftId);
		assertThat(second.body().get("nextCursor").isNull()).isTrue();

		// Herkese açık akışın imleci bu listede geçmez; başka yazar istekle seçilemez.
		assertThat(call("GET", MINE + "?cursor=cDF8MjAyNi0wMS0wMVQwMDowMDowMFp8" , writerToken, null).status())
				.isEqualTo(400);
		assertThat(ids(call("GET", MINE + "?authorId=" + writer, token(newAccount(), "PLAYER"), null))).isEmpty();
		assertThat(call("GET", MINE, null, null).status()).isEqualTo(401);
		assertThat(call("GET", MINE + "?limit=51", writerToken, null).status()).isEqualTo(400);
		assertThat(call("GET", MINE + "?scope=OFFICIAL", writerToken, null).status()).isEqualTo(403);
		assertThat(call("GET", MINE + "?scope=OFFICIAL", token(UUID.randomUUID(), "MODERATOR"), null).status())
				.isEqualTo(403);
	}

	@Test
	void administratorsListEveryOfficialAnnouncementIncludingOtherAdministratorsDrafts()
			throws IOException, InterruptedException {
		UUID first = newAccount();
		UUID second = newAccount();
		String draftId = draft(token(first, "ADMIN"), "ANNOUNCEMENT");
		String liveId = published(token(second, "ADMIN"), "ANNOUNCEMENT");
		String newsId = published(token(second, "ADMIN"), "NEWS");
		String viewer = token(newAccount(), "ADMIN");

		List<String> official = ids(call("GET", MINE + "?scope=OFFICIAL&limit=50", viewer, null));

		assertThat(official).contains(draftId, liveId).doesNotContain(newsId);
		assertThat(ids(call("GET", MINE + "?scope=OFFICIAL&status=DRAFT&limit=50", viewer, null))).contains(draftId)
				.doesNotContain(liveId);
		assertThat(call("GET", MINE + "?scope=OFFICIAL&type=NEWS", viewer, null).status()).isEqualTo(400);
		assertThat(ids(call("GET", MINE, viewer, null))).isEmpty();
	}
}
