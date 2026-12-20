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
 * Haberler → Topluluk (2026-12-19, V200): oylama, yorumlar, bildirim olayları (outbox), görsele bağlı yayın kuralı, son taslak,
 * çoklu kategori + birleşik arama ve hesap silme. Gerçek HTTP portu, güvenlik zinciri ve PostgreSQL üzerinde çalışır.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class NewsInteractionHttpIntegrationTest extends ContentApiTestSupport {

	private static final String UP = "{\"vote\":\"UP\"}";
	private static final String DOWN = "{\"vote\":\"DOWN\"}";

	private String vote(String id) {
		return CONTENTS + "/" + id + "/vote";
	}

	private String comments(String id) {
		return CONTENTS + "/" + id + "/comments";
	}

	private List<Map<String, Object>> outbox(String type, String aggregateId) {
		return jdbc.queryForList("select aggregate_id, cast(payload as text) as payload from outbox_events where event_type = ?"
				+ " and (aggregate_id = ? or payload ->> 'contentId' = ?)", type, UUID.fromString(aggregateId), aggregateId);
	}

	private static String comment(String body, String parentId) {
		return parentId == null ? "{\"body\":\"%s\"}".formatted(body) : "{\"body\":\"%s\",\"parentId\":\"%s\"}".formatted(body, parentId);
	}

	@Test
	void votesAreOnePerPersonChangeableRemovableAndShownOnDetailAndFeed() throws IOException, InterruptedException {
		String ownerToken = token(newAccount());
		String voterToken = token(newAccount());
		String otherToken = token(newAccount());
		String id = published(ownerToken, "NEWS");

		Reply first = call("PUT", vote(id), voterToken, UP);
		assertThat(first.status()).isEqualTo(200);
		assertThat(first.body().get("myVote").asString()).isEqualTo("UP");
		assertThat(first.body().get("score").asInt()).isEqualTo(1);
		// Aynı oyun tekrarı sayacı artırmaz.
		assertThat(call("PUT", vote(id), voterToken, UP).body().get("upvoteCount").asInt()).isEqualTo(1);
		assertThat(call("PUT", vote(id), otherToken, DOWN).body().get("score").asInt()).isZero();

		Reply changed = call("PUT", vote(id), voterToken, DOWN);
		assertThat(changed.body().get("upvoteCount").asInt()).isZero();
		assertThat(changed.body().get("downvoteCount").asInt()).isEqualTo(2);
		assertThat(changed.body().get("score").asInt()).isEqualTo(-2);

		// Sayfa yenilenince oy korunur: detay ve akış kartı çağıranın oyunu taşır.
		JsonNode detail = call("GET", CONTENTS + "/" + id, voterToken, null).body().get("interaction");
		assertThat(detail.get("myVote").asString()).isEqualTo("DOWN");
		assertThat(detail.get("score").asInt()).isEqualTo(-2);
		JsonNode card = items(call("GET", CONTENTS + "?limit=50", voterToken, null)).stream()
				.filter(item -> item.get("id").asString().equals(id)).findFirst().orElseThrow().get("interaction");
		assertThat(card.get("myVote").asString()).isEqualTo("DOWN");
		assertThat(call("GET", CONTENTS + "/" + id, null, null).body().get("interaction").get("myVote").isNull()).isTrue();

		Reply removed = call("DELETE", vote(id), voterToken, null);
		assertThat(removed.status()).isEqualTo(200);
		assertThat(removed.body().get("myVote").isNull()).isTrue();
		assertThat(removed.body().get("score").asInt()).isEqualTo(-1);
		assertThat(call("PUT", vote(id), null, UP).status()).isEqualTo(401);
		assertThat(call("PUT", vote(id), voterToken, "{\"vote\":\"SIDEWAYS\"}").status()).isEqualTo(400);
	}

	@Test
	void upvoteNotifiesTheOwnerOnceAndOwnOrDownVotesNeverNotify() throws IOException, InterruptedException {
		String ownerToken = token(newAccount());
		String voterToken = token(newAccount());
		String id = published(ownerToken, "NEWS");

		call("PUT", vote(id), voterToken, UP);
		call("PUT", vote(id), voterToken, UP);
		call("DELETE", vote(id), voterToken, null);
		call("PUT", vote(id), voterToken, DOWN);
		call("PUT", vote(id), voterToken, UP);
		call("PUT", vote(id), ownerToken, UP);

		List<Map<String, Object>> events = outbox("NewsUpvoted", id);
		assertThat(events).hasSize(1);
		assertThat(events.getFirst().get("payload").toString()).contains("\"recipientId\"").doesNotContain("title");
		assertThat(outbox("NewsDownvoted", id)).isEmpty();
	}

	@Test
	void draftsCannotBeVotedOrCommentedAndOthersDoNotLearnTheyExist() throws IOException, InterruptedException {
		String ownerToken = token(newAccount());
		String id = draft(ownerToken, "NEWS");

		assertThat(call("PUT", vote(id), ownerToken, UP).status()).isEqualTo(409);
		assertThat(call("POST", comments(id), ownerToken, comment("Merhaba", null)).status()).isEqualTo(409);
		assertThat(call("PUT", vote(id), token(newAccount()), UP).status()).isEqualTo(404);
		assertThat(call("GET", comments(id), null, null).status()).isEqualTo(404);
	}

	@Test
	void commentsRepliesNotificationsAndDeletionRules() throws IOException, InterruptedException {
		UUID owner = newAccount();
		UUID reader = newAccount();
		UUID replier = newAccount();
		String ownerToken = token(owner);
		String readerToken = token(reader);
		String replierToken = token(replier);
		String id = published(ownerToken, "NEWS");

		Reply root = call("POST", comments(id), readerToken, comment("Harika haber", null));
		assertThat(root.status()).isEqualTo(201);
		String rootId = root.text("id");
		Reply reply = call("POST", comments(id), replierToken, comment("Katiliyorum", rootId));
		assertThat(reply.status()).isEqualTo(201);
		// Yanıta yanıt kök yorumun altına yerleşir (tek seviye).
		Reply nested = call("POST", comments(id), readerToken, comment("Tesekkurler", reply.text("id")));
		assertThat(nested.text("parentId")).isEqualTo(rootId);
		assertThat(call("POST", comments(id), ownerToken, comment("Yazarin yorumu", null)).status()).isEqualTo(201);

		// Kendi haberine yorum bildirim üretmez; yanıt üst yorumun yazarına da gider.
		List<Map<String, Object>> events = outbox("NewsCommented", id);
		assertThat(events).hasSize(3);
		assertThat(events.stream().map(event -> event.get("payload").toString()))
				.anyMatch(payload -> payload.contains(reader.toString()) && payload.contains("\"isReply\": true"));

		Reply page = call("GET", comments(id), null, null);
		assertThat(page.status()).isEqualTo(200);
		assertThat(page.body().get("commentCount").asInt()).isEqualTo(4);
		assertThat(items(page)).hasSize(4);
		assertThat(call("GET", CONTENTS + "/" + id, null, null).body().get("interaction").get("commentCount").asInt())
				.isEqualTo(4);

		// Başkası silemez; yazar siler, metni kaybolur ve yanıtı olduğu için yer tutucu kalır.
		assertThat(call("DELETE", comments(id) + "/" + rootId, replierToken, null).status()).isEqualTo(403);
		assertThat(call("DELETE", comments(id) + "/" + rootId, readerToken, null).status()).isEqualTo(204);
		JsonNode placeholder = items(call("GET", comments(id), null, null)).getFirst();
		assertThat(placeholder.get("id").asString()).isEqualTo(rootId);
		assertThat(placeholder.get("status").asString()).isEqualTo("DELETED");
		assertThat(placeholder.get("body").isNull()).isTrue();
		assertThat(placeholder.get("authorId").isNull()).isTrue();
		assertThat(call("DELETE", comments(id) + "/" + rootId, readerToken, null).status()).isEqualTo(404);

		// Moderatör başkasının yorumunu kaldırır.
		assertThat(call("DELETE", comments(id) + "/" + reply.text("id"), token(UUID.randomUUID(), "MODERATOR"), null)
				.status()).isEqualTo(204);
		assertThat(call("GET", comments(id), null, null).body().get("commentCount").asInt()).isEqualTo(2);
		assertThat(call("POST", comments(id), readerToken, "{\"body\":\"   \"}").status()).isEqualTo(400);
		assertThat(call("POST", comments(id), null, comment("Misafir", null)).status()).isEqualTo(401);
	}

	@Test
	void imageMakesTheBodyMinimumOptionalOnlyWhileAValidImageExists() throws IOException, InterruptedException {
		String ownerToken = token(newAccount());
		String shortWithoutImage = call("POST", CONTENTS, ownerToken,
				"{\"type\":\"NEWS\",\"title\":\"Kisa haber %s\",\"body\":\"Kisa\"}".formatted(UUID.randomUUID())).text("id");
		Reply refused = call("POST", CONTENTS + "/" + shortWithoutImage + "/publish", ownerToken, null);
		assertThat(refused.status()).isEqualTo(422);
		assertThat(refused.body().get("issues").toString()).contains("BODY_TOO_SHORT");

		String withImage = call("POST", CONTENTS, ownerToken,
				"{\"type\":\"NEWS\",\"title\":\"Gorselli haber %s\"}".formatted(UUID.randomUUID())).text("id");
		Reply image = upload(withImage, ownerToken, TestImages.png(40, 30), null, null);
		assertThat(image.status()).isEqualTo(201);
		assertThat(call("POST", CONTENTS + "/" + withImage + "/publish", ownerToken, null).status()).isEqualTo(200);

		// Görselli kısa haberin son görseli silinemez (görselsiz kural sağlanmaz); başlık kuralı ise her zaman geçerlidir.
		assertThat(call("DELETE", CONTENTS + "/" + withImage + "/images/" + image.text("id"), ownerToken, null).status())
				.isEqualTo(422);
		assertThat(call("PATCH", CONTENTS + "/" + withImage, ownerToken, "{\"title\":\"Kis\"}").status()).isEqualTo(422);
		assertThat(call("PATCH", CONTENTS + "/" + withImage, ownerToken, "{\"summary\":\"Yeni ozet\"}").status())
				.isEqualTo(200);
	}

	@Test
	void latestDraftIsTheMostRecentlySavedOwnDraft() throws IOException, InterruptedException {
		String ownerToken = token(newAccount());
		assertThat(call("GET", MINE + "/latest-draft", ownerToken, null).status()).isEqualTo(204);
		String older = draft(ownerToken, "NEWS");
		String newer = draft(ownerToken, "NEWS");
		published(ownerToken, "NEWS");
		assertThat(call("GET", MINE + "/latest-draft", ownerToken, null).text("id")).isEqualTo(newer);

		assertThat(call("PATCH", CONTENTS + "/" + older, ownerToken, "{\"summary\":\"Guncel ozet\"}").status())
				.isEqualTo(200);
		Reply latest = call("GET", MINE + "/latest-draft?type=NEWS", ownerToken, null);
		assertThat(latest.text("id")).isEqualTo(older);
		assertThat(latest.text("status")).isEqualTo("DRAFT");
		assertThat(latest.raw().headers().firstValue("Cache-Control").orElse("")).contains("no-store");

		assertThat(call("GET", MINE + "/latest-draft", token(newAccount()), null).status()).isEqualTo(204);
		assertThat(call("GET", MINE + "/latest-draft", null, null).status()).isEqualTo(401);
		assertThat(call("GET", MINE + "/latest-draft?type=ANNOUNCEMENT", ownerToken, null).status()).isEqualTo(403);
	}

	@Test
	void feedFiltersByAnyOfSeveralCategoriesAndMatchesGameNamesInTheUnifiedSearch()
			throws IOException, InterruptedException {
		String ownerToken = token(newAccount());
		String marker = UUID.randomUUID().toString().substring(0, 8);
		String rpg = publishedWith(ownerToken, "Ejderha " + marker, List.of("RPG"));
		String pc = publishedWith(ownerToken, "Donanim " + marker, List.of("PC"));
		String other = publishedWith(ownerToken, "Diger " + marker, List.of("ESPORTS"));
		UUID game = UUID.randomUUID();
		jdbc.update("update contents set game_id = ? where id = ?", game, UUID.fromString(other));

		assertThat(ids(call("GET", CONTENTS + "?limit=50&categories=RPG&categories=PC", null, null)))
				.contains(rpg, pc).doesNotContain(other);
		assertThat(ids(call("GET", CONTENTS + "?limit=50&q=" + marker + "&categories=RPG", null, null)))
				.containsExactly(rpg);

		String gameSearch = CONTENTS + "?limit=50&q=zzqq" + marker + "&matchGameIds=" + game;
		assertThat(ids(call("GET", gameSearch, null, null))).containsExactly(other);
		// Oyun eşleşmesi aramayı genişletir ama kategori filtresiyle birlikte (VE) çalışır.
		assertThat(ids(call("GET", gameSearch + "&categories=RPG", null, null))).isEmpty();
		assertThat(call("GET", CONTENTS + "?categories=rpg", null, null).status()).isEqualTo(400);
		// Yeni oyun türü kategorileri katalogda.
		assertThat(call("GET", "/api/v1/content/categories", null, null).body().toString()).contains("\"GENRE\"");
	}

	@Test
	void erasingAVoterAndCommenterDropsVotesAndAnonymisesComments() throws IOException, InterruptedException {
		String ownerToken = token(newAccount());
		UUID leaver = UUID.randomUUID();
		String leaverToken = token(leaver);
		String id = published(ownerToken, "NEWS");
		call("PUT", vote(id), leaverToken, UP);
		String commentId = call("POST", comments(id), leaverToken, comment("Gidiyorum", null)).text("id");
		call("POST", comments(id), ownerToken, comment("Yanit", commentId));

		assertThat(erase(leaver)).isEqualTo(204);

		JsonNode interaction = call("GET", CONTENTS + "/" + id, null, null).body().get("interaction");
		assertThat(interaction.get("upvoteCount").asInt()).isZero();
		assertThat(interaction.get("commentCount").asInt()).isEqualTo(1);
		assertThat(jdbc.queryForObject("select count(*) from content_comments where author_id = ?", Integer.class, leaver))
				.isZero();
		assertThat(jdbc.queryForObject("select count(*) from content_votes where user_id = ?", Integer.class, leaver))
				.isZero();
	}

	private String publishedWith(String ownerToken, String title, List<String> categories)
			throws IOException, InterruptedException {
		String id = call("POST", CONTENTS, ownerToken, """
				{"type":"NEWS","title":"%s","body":"Yayin kurallarini karsilayacak kadar uzun bir govde metni."}"""
				.formatted(title)).text("id");
		String codes = String.join("\",\"", categories);
		assertThat(call("PUT", CONTENTS + "/" + id + "/categories", ownerToken, "{\"categories\":[\"" + codes + "\"]}")
				.status()).isEqualTo(200);
		assertThat(call("POST", CONTENTS + "/" + id + "/publish", ownerToken, null).status()).isEqualTo(200);
		return id;
	}
}
