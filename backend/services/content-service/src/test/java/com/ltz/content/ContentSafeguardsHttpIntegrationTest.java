package com.ltz.content;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import tools.jackson.databind.JsonNode;

/**
 * Kötüye kullanım korumaları (SECURITY.md §10, §12; CONT-18) ve görsel alternatif metni. Oran sınırları testte küçültülür;
 * gövde sınırı varsayılandır (256 KiB).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = { "ltz.content.rate-limit.writes-per-minute=25", "ltz.content.rate-limit.admin-writes-per-minute=30",
				"ltz.content.rate-limit.image-uploads-per-hour=6", "ltz.content.rate-limit.link-checks-per-minute=2" })
class ContentSafeguardsHttpIntegrationTest extends ContentApiTestSupport {

	private static final String HUGE = "{\"type\":\"NEWS\",\"title\":\"" + "a".repeat(300_000) + "\"}";

	@Test
	void anOversizedBodyIsRejectedWithAndWithoutADeclaredLength() throws IOException, InterruptedException {
		String writer = token(newAccount(), "PLAYER");

		Reply declared = call("POST", CONTENTS, writer, HUGE);
		// Uzunluk bildirilmeyen (parçalı) gövde: sınır okurken uygulanır.
		Reply chunked = send("POST", CONTENTS, writer, "application/json", HttpRequest.BodyPublishers
				.ofInputStream(() -> new ByteArrayInputStream(HUGE.getBytes(StandardCharsets.UTF_8))));

		assertThat(declared.status()).isEqualTo(413);
		assertThat(declared.raw().headers().firstValue("Content-Type").orElse("")).contains("application/problem+json");
		assertThat(chunked.status()).isEqualTo(413);
		assertThat(call("POST", CONTENTS, null, HUGE).status()).isEqualTo(413);
		// En uzun geçerli gövde (20 000 karakter) sınırın çok altındadır.
		assertThat(call("POST", CONTENTS, writer, "{\"type\":\"NEWS\",\"title\":\"Uzun govde\",\"body\":\""
				+ "ş".repeat(20_000) + "\"}").status()).isEqualTo(201);
	}

	@Test
	void parallelRequestsCannotExceedTheHourlyCreationQuota() throws InterruptedException, ExecutionException {
		String writer = token(newAccount(), "PLAYER");
		int attempts = 20;
		CountDownLatch start = new CountDownLatch(1);
		List<Integer> statuses = new ArrayList<>();
		try (ExecutorService executor = Executors.newFixedThreadPool(attempts)) {
			List<Future<Integer>> calls = new ArrayList<>();
			for (int index = 0; index < attempts; index++) {
				Callable<Integer> create = () -> {
					start.await();
					return call("POST", CONTENTS, writer, draftBody("NEWS")).status();
				};
				calls.add(executor.submit(create));
			}
			start.countDown();
			for (Future<Integer> pending : calls) {
				statuses.add(pending.get());
			}
		}

		Map<Integer, Long> byStatus = statuses.stream()
				.collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
		assertThat(byStatus).containsOnly(Map.entry(201, 10L), Map.entry(429, 10L));
	}

	@Test
	void writesAreLimitedPerUserWithARetryHintAndReadsAreNot() throws IOException, InterruptedException {
		String writer = token(newAccount(), "PLAYER");
		String missing = CONTENTS + "/" + UUID.randomUUID();
		for (int index = 0; index < 25; index++) {
			assertThat(call("DELETE", missing, writer, null).status()).isEqualTo(404);
		}

		Reply limited = call("DELETE", missing, writer, null);

		assertThat(limited.status()).isEqualTo(429);
		assertThat(Long.parseLong(limited.raw().headers().firstValue("Retry-After").orElseThrow())).isBetween(1L, 60L);
		assertThat(call("GET", CONTENTS, writer, null).status()).isEqualTo(200);
		assertThat(call("DELETE", missing, token(UUID.randomUUID(), "PLAYER"), null).status()).isEqualTo(404);
		// Yönetici yazmaları ayrı ve daha geniş sınıftır.
		String admin = token(UUID.randomUUID(), "ADMIN");
		for (int index = 0; index < 30; index++) {
			assertThat(call("DELETE", missing, admin, null).status()).isEqualTo(404);
		}
		assertThat(call("DELETE", missing, admin, null).status()).isEqualTo(429);
	}

	@Test
	void imageUploadsAndExternallyVerifiedLinksHaveTheirOwnLimits() throws IOException, InterruptedException {
		String writer = token(newAccount(), "PLAYER");
		String id = draft(writer, "NEWS");
		for (int index = 0; index < 6; index++) {
			assertThat(upload(id, writer, TestImages.png(8, 8), null, null).status()).isEqualTo(201);
		}
		assertThat(upload(id, writer, TestImages.png(8, 8), null, null).status()).isEqualTo(429);
		// Görsel sınırı diğer yazmaları tüketmez.
		assertThat(call("PATCH", CONTENTS + "/" + id, writer, "{\"title\":\"Baska yazma islemi\"}").status())
				.isEqualTo(200);

		String linker = token(UUID.randomUUID(), "ADMIN");
		String link = CONTENTS + "/" + UUID.randomUUID() + "/event";
		String body = "{\"eventId\":\"" + UUID.randomUUID() + "\"}";
		assertThat(call("PUT", link, linker, body).status()).isEqualTo(404);
		assertThat(call("PUT", link, linker, body).status()).isEqualTo(404);
		assertThat(call("PUT", link, linker, body).status()).isEqualTo(429);
	}

	@Test
	void optionalAlternativeTextsAreStoredAndTheCoverFollowsTheShownLanguage() throws IOException, InterruptedException {
		String writer = token(newAccount(), "PLAYER");
		String id = draft(writer, "NEWS");
		assertThat(upload(id, writer, TestImages.png(8, 8), "x".repeat(301), null).status()).isEqualTo(400);
		assertThat(upload(id, writer, TestImages.png(8, 8), "satir\nsonu", null).status()).isEqualTo(400);

		Reply cover = upload(id, writer, TestImages.png(12, 8), "  Kırmızı bir oyun ekranı  ", null);
		Reply second = upload(id, writer, TestImages.png(10, 8), "", "A second screenshot");

		assertThat(cover.status()).isEqualTo(201);
		assertThat(second.status()).isEqualTo(201);
		assertThat(cover.text("altTr")).isEqualTo("Kırmızı bir oyun ekranı");
		assertThat(cover.body().get("altEn").isNull()).isTrue();
		assertThat(second.body().get("altTr").isNull()).isTrue();
		assertThat(second.text("altEn")).isEqualTo("A second screenshot");
		assertThat(call("PUT", CONTENTS + "/" + id + "/translations/en", writer,
				"{\"title\":\"English title\",\"body\":\"This English body is clearly longer than thirty characters.\"}")
				.status()).isEqualTo(200);
		assertThat(call("POST", CONTENTS + "/" + id + "/publish", writer, null).status()).isEqualTo(200);
		JsonNode images = call("GET", CONTENTS + "/" + id, null, null).body().get("images");
		assertThat(images.get(0).get("altTr").asString()).isEqualTo("Kırmızı bir oyun ekranı");
		for (String locale : new String[] { "tr", "en" }) {
			JsonNode card = items(call("GET", CONTENTS + "?limit=50&locale=" + locale, null, null)).stream()
					.filter(item -> id.equals(item.get("id").asString())).findFirst().orElseThrow();
			// İngilizce alternatif metin yoksa mevcut dildeki metin kullanılır.
			assertThat(card.get("coverImageAlt").asString()).isEqualTo("Kırmızı bir oyun ekranı");
		}
	}
}
